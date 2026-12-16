package com.example.cameraselect.capture

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

const val OBJECT_TARGET_RETENTION_MS = 10_000L

data class VisualTrackResult(
    /** Full target geometry. It may extend outside [0..1] while the object is entering or leaving. */
    val bounds: NormalizedRectF,
    val confidence: Float,
    /**
     * True while the target is temporarily missing (occluded or outside the frame)
     * but still inside its retention window.
     */
    val isSearching: Boolean,
    /** True only once the target has expired and tracking has ended. */
    val isLost: Boolean,
    /** Target geometry clipped to the visible preview, suitable for drawing and metering. */
    val visibleBounds: NormalizedRectF = bounds.clippedToUnit(),
    val isVisible: Boolean = !isSearching && !isLost,
    val isPartiallyVisible: Boolean = false,
    val missingForMs: Long = 0L,
    val remainingHoldMs: Long = OBJECT_TARGET_RETENTION_MS
)

/**
 * Visual patch tracker using visibility-aware normalized cross-correlation.
 *
 * The tracker deliberately separates target lifetime from frame-to-frame matching:
 * a target that leaves the frame or becomes occluded remains alive for
 * [TARGET_RETENTION_MS] since its last confirmed sighting. While absent it coasts
 * with a constant-velocity motion model, searches locally, and periodically runs a
 * full-frame multi-scale search for re-entry. A permanent anchor template prevents
 * drift while a slowly adapting secondary template handles gradual appearance
 * changes.
 */
class VisualObjectTracker(
    private val templateGridSize: Int = 16,
    private val retentionMs: Long = TARGET_RETENTION_MS
) {
    private val sampleCount = templateGridSize * templateGridSize

    private val anchor = FloatArray(sampleCount)
    private val recent = FloatArray(sampleCount)
    private val anchorGx = FloatArray(sampleCount)
    private val anchorGy = FloatArray(sampleCount)
    private val recentGx = FloatArray(sampleCount)
    private val recentGy = FloatArray(sampleCount)

    private val candidateRaw = FloatArray(sampleCount)
    private val candidateGx = FloatArray(sampleCount)
    private val candidateGy = FloatArray(sampleCount)
    private val candidateValid = BooleanArray(sampleCount)
    private val blendRaw = FloatArray(sampleCount)
    private val blendGx = FloatArray(sampleCount)
    private val blendGy = FloatArray(sampleCount)

    private var anchorStats = FullStats.EMPTY
    private var recentStats = FullStats.EMPTY

    private var active = false
    private var centerX = 0.5f
    private var centerY = 0.5f
    private var boxWidth = 0.18f
    private var boxHeight = 0.18f
    /** Normalized image widths/heights per second. */
    private var velocityX = 0f
    private var velocityY = 0f
    private var minBoxWidth = 0.06f
    private var maxBoxWidth = 0.60f
    private var minBoxHeight = 0.06f
    private var maxBoxHeight = 0.60f

    private var clockMs = 0L
    private var lastConfirmedMs = 0L
    private var searching = false
    private var lastVisibleFraction = 1f
    private var lastWasPartial = false

    private var pendingSinceMs = -1L
    private var pendingCenterX = 0f
    private var pendingCenterY = 0f
    private var lastGlobalSearchMs = Long.MIN_VALUE / 4

    val isTracking: Boolean get() = active

    fun reset() {
        active = false
        velocityX = 0f
        velocityY = 0f
        searching = false
        pendingSinceMs = -1L
        lastGlobalSearchMs = Long.MIN_VALUE / 4
    }

    fun startTracking(
        luma: IntArray,
        frameWidth: Int,
        frameHeight: Int,
        initialBounds: NormalizedRectF,
        nowMs: Long = clockMs
    ): Boolean {
        if (!validFrame(luma, frameWidth, frameHeight)) return false

        boxWidth = initialBounds.width.coerceIn(MIN_BOX_SIZE, MAX_INITIAL_BOX_SIZE)
        boxHeight = initialBounds.height.coerceIn(MIN_BOX_SIZE, MAX_INITIAL_BOX_SIZE)
        minBoxWidth = (boxWidth * 0.60f).coerceAtLeast(0.055f)
        maxBoxWidth = (boxWidth * 1.55f).coerceAtMost(0.68f)
        minBoxHeight = (boxHeight * 0.60f).coerceAtLeast(0.055f)
        maxBoxHeight = (boxHeight * 1.55f).coerceAtMost(0.68f)

        // Keep the center on-screen at selection time, but do not force the whole
        // box inside the frame: an object may already be partially cut off.
        centerX = initialBounds.centerX.coerceIn(0f, 1f)
        centerY = initialBounds.centerY.coerceIn(0f, 1f)
        velocityX = 0f
        velocityY = 0f
        clockMs = nowMs
        lastConfirmedMs = nowMs
        lastGlobalSearchMs = Long.MIN_VALUE / 4
        pendingSinceMs = -1L

        val valid = sampleRaw(
            luma, frameWidth, frameHeight,
            centerX, centerY, boxWidth, boxHeight,
            candidateRaw, candidateValid
        )
        if (valid < minVisibleSamples()) return false

        for (i in 0 until sampleCount) {
            anchor[i] = if (candidateValid[i]) candidateRaw[i] else 0f
            recent[i] = anchor[i]
        }
        computeGradients(anchor, anchorGx, anchorGy)
        computeGradients(recent, recentGx, recentGy)
        anchorStats = computeFullStats(anchor, anchorGx, anchorGy)
        recentStats = computeFullStats(recent, recentGx, recentGy)

        active = true
        searching = false
        lastVisibleFraction = valid / sampleCount.toFloat()
        lastWasPartial = lastVisibleFraction < FULL_VISIBILITY_FRACTION
        return true
    }

    fun update(
        luma: IntArray,
        frameWidth: Int,
        frameHeight: Int,
        nowMs: Long = clockMs + DEFAULT_UPDATE_INTERVAL_MS
    ): VisualTrackResult? {
        if (!active) return null
        if (!validFrame(luma, frameWidth, frameHeight)) {
            return VisualTrackResult(
                bounds = currentBounds(),
                confidence = 0f,
                isSearching = searching,
                isLost = false
            )
        }

        lastFrameLuma = luma
        lastFrameWidth = frameWidth
        lastFrameHeight = frameHeight

        val dtMs = (nowMs - clockMs).coerceAtLeast(1L)
        if (nowMs > clockMs) clockMs = nowMs
        val now = clockMs

        if (expireIfNeeded(now)) {
            return VisualTrackResult(
                bounds = currentBounds(),
                confidence = 0f,
                isSearching = false,
                isLost = true,
                isVisible = false,
                remainingHoldMs = 0L
            )
        }

        // A completely flat patch has no usable structure. Keep holding it gently
        // rather than treating low correlation as the object disappearing.
        val templateGradientEnergy = sqrt(
            anchorStats.gxNorm * anchorStats.gxNorm + anchorStats.gyNorm * anchorStats.gyNorm
        )
        if (anchorStats.lumaNorm < 1e-3f && templateGradientEnergy < 1e-3f) {
            lastConfirmedMs = now
            return buildResult(0.5f, isSearching = false, isLost = false)
        }

        val dtSec = dtMs / 1000f
        val predX = (centerX + velocityX * dtSec * PREDICTION_GAIN).coerceIn(EXTENDED_MIN, EXTENDED_MAX)
        val predY = (centerY + velocityY * dtSec * PREDICTION_GAIN).coerceIn(EXTENDED_MIN, EXTENDED_MAX)

        if (!searching) {
            val hit = searchLocal(luma, frameWidth, frameHeight, predX, predY, localSearchRadius(), LOOKUP_SCALES)
            if (hit.score >= KEEP_CONFIDENCE_THRESHOLD) {
                commitHit(hit, now, dtMs, allowAdapt = true)
                return buildResult(hit.score, isSearching = false, isLost = false)
            }
            // Give a visibly occluded target a second, slightly wider local look
            // before declaring it missing.
            val wider = searchLocal(
                luma, frameWidth, frameHeight, predX, predY,
                localSearchRadius() * 1.65f, LOOKUP_SCALES
            )
            if (wider.score >= KEEP_CONFIDENCE_THRESHOLD) {
                commitHit(wider, now, dtMs, allowAdapt = true)
                return buildResult(wider.score, isSearching = false, isLost = false)
            }
            searching = true
        }

        var reacquireHit: SearchHit? = null

        val localRadius = max(boxWidth * 1.05f, boxHeight * 1.05f).coerceAtLeast(0.20f)
        val local = searchLocal(
            luma, frameWidth, frameHeight, predX, predY,
            localRadius, LOOKUP_SCALES
        )
        // Near the retention deadline, scan the whole frame every update so an
        // object that reappears in the last frames cannot be missed by the normal
        // global-search throttle and expire on the next callback.
        val nearDeadline = now - lastConfirmedMs >= retentionMs - GLOBAL_SEARCH_INTERVAL_MS
        if (isReacquireCandidate(local, requireMargin = false)) {
            reacquireHit = local
        } else if (nearDeadline || now - lastGlobalSearchMs >= GLOBAL_SEARCH_INTERVAL_MS) {
            lastGlobalSearchMs = now
            val global = searchGlobal(luma, frameWidth, frameHeight)
            if (isReacquireCandidate(global, requireMargin = true)) {
                reacquireHit = global
            }
        }

        if (reacquireHit != null) {
            val hit = reacquireHit
            if (pendingSinceMs >= 0 && matchesPending(hit)) {
                // A second consistent sighting confirms re-acquisition. Verify it
                // against a full-frame scan as well, so a local lookalike with an
                // identical twin elsewhere cannot be accepted just because the real
                // target left the frame in that direction.
                lastGlobalSearchMs = now
                val verified = searchGlobal(luma, frameWidth, frameHeight)
                if (matchesPending(verified) && isReacquireCandidate(verified, requireMargin = true)) {
                    commitHit(verified, now, dtMs, allowAdapt = true)
                    return buildResult(verified.score, isSearching = false, isLost = false)
                }
            }

            val withinOriginalDeadline = now - lastConfirmedMs < retentionMs
            if (pendingSinceMs < 0 && withinOriginalDeadline) {
                pendingSinceMs = now
                pendingCenterX = hit.cx
                pendingCenterY = hit.cy
            } else if (pendingSinceMs >= 0 && !matchesPending(hit) && withinOriginalDeadline) {
                // Replace an unrelated tentative candidate while still within the
                // normal retention window. Once the deadline has passed, the pending
                // window can only confirm the candidate it started with.
                pendingSinceMs = now
                pendingCenterX = hit.cx
                pendingCenterY = hit.cy
            }
            coast(dtSec)
            return buildResult(
                max(local.score, 0f),
                isSearching = true,
                isLost = false,
                extraRemainingMs = if (pendingSinceMs >= 0) {
                    (retentionMs - (now - lastConfirmedMs)).coerceAtLeast(
                        CONFIRM_GRACE_MS - (now - pendingSinceMs)
                    )
                } else null
            )
        }

        // A stale pending candidate must not keep a target alive forever.
        if (pendingSinceMs >= 0 && now - pendingSinceMs > CONFIRM_GRACE_MS) {
            pendingSinceMs = -1L
            if (now - lastConfirmedMs >= retentionMs) {
                expire()
                return VisualTrackResult(
                    bounds = currentBounds(),
                    confidence = local.score.coerceAtLeast(0f),
                    isSearching = false,
                    isLost = true,
                    isVisible = false,
                    remainingHoldMs = 0L
                )
            }
        }

        coast(dtSec)
        return buildResult(local.score.coerceAtLeast(0f), isSearching = true, isLost = false)
    }

    /**
     * Nudges the target box scale toward an externally detected object that is
     * already associated with this target. Position remains owned by the visual
     * tracker so a jittery detector box cannot drag the target away.
     */
    fun refineBounds(externalBounds: NormalizedRectF) {
        if (!active) return
        val w = externalBounds.width.coerceIn(minBoxWidth, maxBoxWidth)
        val h = externalBounds.height.coerceIn(minBoxHeight, maxBoxHeight)
        boxWidth = boxWidth * 0.78f + w * 0.22f
        boxHeight = boxHeight * 0.78f + h * 0.22f
    }

    private fun expireIfNeeded(now: Long): Boolean {
        if (pendingSinceMs >= 0 && now - pendingSinceMs > CONFIRM_GRACE_MS) {
            pendingSinceMs = -1L
        }
        val hasPendingEvidence = pendingSinceMs >= 0
        if (!hasPendingEvidence && now - lastConfirmedMs >= retentionMs) {
            expire()
            return true
        }
        return false
    }

    private fun expire() {
        active = false
        searching = false
        pendingSinceMs = -1L
        velocityX = 0f
        velocityY = 0f
    }

    private fun commitHit(hit: SearchHit, now: Long, dtMs: Long, allowAdapt: Boolean) {
        val dtSec = (dtMs / 1000f).coerceAtLeast(0.001f)
        val observedVx = ((hit.cx - centerX) / dtSec).coerceIn(-1.6f, 1.6f)
        val observedVy = ((hit.cy - centerY) / dtSec).coerceIn(-1.6f, 1.6f)
        val velocityBlend = if (searching) 0.65f else 0.40f
        velocityX = velocityX * (1f - velocityBlend) + observedVx * velocityBlend
        velocityY = velocityY * (1f - velocityBlend) + observedVy * velocityBlend
        centerX = hit.cx
        centerY = hit.cy
        boxWidth = hit.w.coerceIn(minBoxWidth, maxBoxWidth)
        boxHeight = hit.h.coerceIn(minBoxHeight, maxBoxHeight)
        lastConfirmedMs = now
        pendingSinceMs = -1L
        searching = false
        lastVisibleFraction = hit.visibility
        lastWasPartial = hit.visibility < FULL_VISIBILITY_FRACTION

        if (allowAdapt && !lastWasPartial && hit.score >= ADAPT_CONFIDENCE_THRESHOLD) {
            val valid = sampleRaw(
                // Re-sample the committed geometry so the adaptation uses exactly
                // the position and scale that was accepted.
                lastFrameLuma ?: return,
                lastFrameWidth,
                lastFrameHeight,
                centerX, centerY, boxWidth, boxHeight,
                blendRaw, candidateValid
            )
            if (valid == sampleCount) {
                // candidateValid now describes the committed, full patch.
                for (i in 0 until sampleCount) {
                    recent[i] = recent[i] * (1f - TEMPLATE_ADAPT_RATE) + blendRaw[i] * TEMPLATE_ADAPT_RATE
                }
                computeGradients(recent, recentGx, recentGy)
                recentStats = computeFullStats(recent, recentGx, recentGy)
            }
        }
    }

    // The current frame is cached only for adapting the recent template after a
    // committed match. It is never retained across frames for matching.
    private var lastFrameLuma: IntArray? = null
    private var lastFrameWidth = 0
    private var lastFrameHeight = 0

    private fun coast(dtSec: Float) {
        centerX = (centerX + velocityX * dtSec * COAST_GAIN).coerceIn(EXTENDED_MIN, EXTENDED_MAX)
        centerY = (centerY + velocityY * dtSec * COAST_GAIN).coerceIn(EXTENDED_MIN, EXTENDED_MAX)
        val decay = exp(-dtSec * COAST_VELOCITY_DECAY)
        velocityX *= decay
        velocityY *= decay
    }

    private fun localSearchRadius(): Float =
        max(max(boxWidth, boxHeight) * 0.95f, 0.16f)

    private fun searchLocal(
        luma: IntArray,
        frameWidth: Int,
        frameHeight: Int,
        predX: Float,
        predY: Float,
        radius: Float,
        scales: FloatArray
    ): SearchHit {
        val marginX = boxWidth * 0.85f
        val marginY = boxHeight * 0.85f
        val validMinX = -marginX
        val validMaxX = 1f + marginX
        val validMinY = -marginY
        val validMaxY = 1f + marginY

        // Intersect the local window with the extended valid center range. When
        // the prediction has coasted outside that range, search the nearest edge
        // instead of producing an inverted (empty) range.
        val rawMinX = predX - radius
        val rawMaxX = predX + radius
        val minCx: Float
        val maxCx: Float
        if (rawMaxX < validMinX) {
            minCx = validMinX
            maxCx = validMinX
        } else if (rawMinX > validMaxX) {
            minCx = validMaxX
            maxCx = validMaxX
        } else {
            minCx = max(validMinX, rawMinX)
            maxCx = min(validMaxX, rawMaxX)
        }

        val rawMinY = predY - radius
        val rawMaxY = predY + radius
        val minCy: Float
        val maxCy: Float
        if (rawMaxY < validMinY) {
            minCy = validMinY
            maxCy = validMinY
        } else if (rawMinY > validMaxY) {
            minCy = validMaxY
            maxCy = validMaxY
        } else {
            minCy = max(validMinY, rawMinY)
            maxCy = min(validMaxY, rawMaxY)
        }

        return runSearch(
            luma, frameWidth, frameHeight,
            minCx, maxCx, minCy, maxCy,
            scales, global = false
        )
    }

    private fun searchGlobal(luma: IntArray, frameWidth: Int, frameHeight: Int): SearchHit {
        val marginX = boxWidth * 0.85f
        val marginY = boxHeight * 0.85f
        return runSearch(
            luma, frameWidth, frameHeight,
            -marginX, 1f + marginX,
            -marginY, 1f + marginY,
            GLOBAL_SCALES, global = true
        )
    }

    private fun runSearch(
        luma: IntArray,
        frameWidth: Int,
        frameHeight: Int,
        minCx: Float,
        maxCx: Float,
        minCy: Float,
        maxCy: Float,
        scales: FloatArray,
        global: Boolean
    ): SearchHit {
        val coarseStepPx = (
            if (global) min(boxWidth * (frameWidth - 1), boxHeight * (frameHeight - 1)) / 9f
            else min(boxWidth * (frameWidth - 1), boxHeight * (frameHeight - 1)) / 7f
            ).roundToInt().coerceIn(3, if (global) 8 else 6)
        val stepX = coarseStepPx / (frameWidth - 1).toFloat()
        val stepY = coarseStepPx / (frameHeight - 1).toFloat()

        val sepX = max(0.055f, boxWidth * 0.55f)
        val sepY = max(0.055f, boxHeight * 0.55f)
        val peaks = mutableListOf<SearchHit>()

        fun recordCoarse(hit: SearchHit) {
            if (hit.score < 0f) return
            val existing = peaks.indexOfFirst {
                !separated(hit.cx, hit.cy, it.cx, it.cy, sepX, sepY)
            }
            if (existing >= 0) {
                if (hit.score > peaks[existing].score) peaks[existing] = hit
            } else {
                peaks += hit
            }
        }

        for (scale in scales) {
            val w = (boxWidth * scale).coerceIn(minBoxWidth, maxBoxWidth)
            val h = (boxHeight * scale).coerceIn(minBoxHeight, maxBoxHeight)
            var cy = minCy
            while (cy <= maxCy + stepY * 0.5f) {
                var cx = minCx
                while (cx <= maxCx + stepX * 0.5f) {
                    val score = evaluateAt(luma, frameWidth, frameHeight, cx, cy, w, h)
                    if (score >= 0f) {
                        recordCoarse(
                            SearchHit(cx, cy, w, h, score, scale, -1f, lastVisibleFraction)
                        )
                    }
                    cx += stepX
                }
                cy += stepY
            }
        }

        if (peaks.isEmpty()) {
            return SearchHit(centerX, centerY, boxWidth, boxHeight, -1f, 1f, -1f, 0f)
        }

        // Refine several spatially distinct peaks, not just the single best coarse
        // sample. Otherwise the eventual winner gets a much better refined score
        // than the unrefined runner-up, making two identical lookalikes appear
        // artificially unambiguous.
        val refined = peaks
            .sortedByDescending { it.score }
            .take(MAX_REFINED_PEAKS)
            .map { refineCandidate(luma, frameWidth, frameHeight, it, minCx, maxCx, minCy, maxCy, stepX, stepY, global) }
            .sortedByDescending { it.score }

        val best = refined.first()
        val runnerUpHit = refined.drop(1).firstOrNull {
            separated(best.cx, best.cy, it.cx, it.cy, sepX, sepY)
        }
        return best.copy(runnerUp = runnerUpHit?.score ?: -1f)
    }

    private fun refineCandidate(
        luma: IntArray,
        frameWidth: Int,
        frameHeight: Int,
        coarse: SearchHit,
        minCx: Float,
        maxCx: Float,
        minCy: Float,
        maxCy: Float,
        stepX: Float,
        stepY: Float,
        global: Boolean
    ): SearchHit {
        var best = coarse
        val fineMinX = (best.cx - stepX).coerceIn(minCx, maxCx)
        val fineMaxX = (best.cx + stepX).coerceIn(minCx, maxCx)
        val fineMinY = (best.cy - stepY).coerceIn(minCy, maxCy)
        val fineMaxY = (best.cy + stepY).coerceIn(minCy, maxCy)
        val fineStepX = 1f / (frameWidth - 1)
        val fineStepY = 1f / (frameHeight - 1)
        var y = fineMinY
        while (y <= fineMaxY + fineStepY * 0.5f) {
            var x = fineMinX
            while (x <= fineMaxX + fineStepX * 0.5f) {
                val score = evaluateAt(luma, frameWidth, frameHeight, x, y, best.w, best.h)
                if (score > best.score) {
                    best = best.copy(cx = x, cy = y, score = score, visibility = lastVisibleFraction)
                }
                x += fineStepX
            }
            y += fineStepY
        }

        // Small scale refinement around this accepted location.
        val scaleStep = if (global) 0.08f else 0.045f
        val baseScale = if (best.scale > 0f) best.scale else 1f
        for (factor in floatArrayOf(-1f, 1f)) {
            val testScale = (baseScale + factor * scaleStep).coerceIn(0.78f, 1.24f)
            val testW = (boxWidth * testScale).coerceIn(minBoxWidth, maxBoxWidth)
            val testH = (boxHeight * testScale).coerceIn(minBoxHeight, maxBoxHeight)
            if (abs(testW - best.w) < 0.002f && abs(testH - best.h) < 0.002f) continue
            for (dy in -1..1) {
                for (dx in -1..1) {
                    val x = (best.cx + dx * fineStepX).coerceIn(fineMinX - stepX, fineMaxX + stepX)
                        .coerceIn(minCx, maxCx)
                    val yy = (best.cy + dy * fineStepY).coerceIn(fineMinY - stepY, fineMaxY + stepY)
                        .coerceIn(minCy, maxCy)
                    val score = evaluateAt(luma, frameWidth, frameHeight, x, yy, testW, testH)
                    if (score > best.score + SCALE_HYSTERESIS) {
                        best = best.copy(
                            cx = x, cy = yy, w = testW, h = testH,
                            score = score, scale = testScale, visibility = lastVisibleFraction
                        )
                    }
                }
            }
        }
        return best
    }

    private fun separated(
        ax: Float, ay: Float, bx: Float, by: Float, sepX: Float, sepY: Float
    ): Boolean = abs(ax - bx) > sepX || abs(ay - by) > sepY

    private fun isReacquireCandidate(hit: SearchHit, requireMargin: Boolean): Boolean {
        if (hit.score < REACQUIRE_CONFIDENCE_THRESHOLD) return false
        if (hit.visibility < MIN_VISIBLE_FRACTION) return false
        if (requireMargin && hit.runnerUp >= 0f &&
            hit.score - hit.runnerUp < REACQUIRE_MARGIN
        ) {
            return false
        }
        return true
    }

    private fun matchesPending(hit: SearchHit): Boolean {
        val tolX = max(boxWidth * 0.45f, 0.055f)
        val tolY = max(boxHeight * 0.45f, 0.055f)
        return abs(hit.cx - pendingCenterX) <= tolX && abs(hit.cy - pendingCenterY) <= tolY
    }

    private fun buildResult(
        confidence: Float,
        isSearching: Boolean,
        isLost: Boolean,
        extraRemainingMs: Long? = null
    ): VisualTrackResult {
        val full = currentBounds()
        val missingForMs = if (isSearching) (clockMs - lastConfirmedMs).coerceAtLeast(0L) else 0L
        val remaining = if (isSearching) {
            (extraRemainingMs ?: (retentionMs - missingForMs)).coerceAtLeast(0L)
        } else {
            retentionMs
        }
        return VisualTrackResult(
            bounds = full,
            confidence = confidence,
            isSearching = isSearching,
            isLost = isLost,
            visibleBounds = full.clippedToUnit(),
            isVisible = !isSearching && !isLost,
            isPartiallyVisible = !isSearching && !isLost && lastWasPartial,
            missingForMs = missingForMs,
            remainingHoldMs = remaining
        )
    }

    private fun currentBounds(): NormalizedRectF {
        val halfW = boxWidth * 0.5f
        val halfH = boxHeight * 0.5f
        return NormalizedRectF(
            left = centerX - halfW,
            top = centerY - halfH,
            right = centerX + halfW,
            bottom = centerY + halfH
        )
    }

    private fun validFrame(luma: IntArray, frameWidth: Int, frameHeight: Int): Boolean =
        frameWidth >= 16 && frameHeight >= 16 && luma.size >= frameWidth * frameHeight

    private fun minVisibleSamples(): Int = max(12, (sampleCount * MIN_VISIBLE_FRACTION).roundToInt())

    private fun evaluateAt(
        luma: IntArray,
        frameWidth: Int,
        frameHeight: Int,
        cxNorm: Float,
        cyNorm: Float,
        wNorm: Float,
        hNorm: Float
    ): Float {
        val validCount = sampleRaw(
            luma, frameWidth, frameHeight,
            cxNorm, cyNorm, wNorm, hNorm,
            candidateRaw, candidateValid
        )
        lastVisibleFraction = validCount / sampleCount.toFloat()
        if (validCount < minVisibleSamples()) return -1f

        if (validCount == sampleCount) {
            computeGradients(candidateRaw, candidateGx, candidateGy)
            val candStats = computeFullStats(candidateRaw, candidateGx, candidateGy)
            val anchorScore = fullSimilarity(
                anchor, anchorGx, anchorGy, anchorStats,
                candidateRaw, candidateGx, candidateGy, candStats
            )
            val recentScore = fullSimilarity(
                recent, recentGx, recentGy, recentStats,
                candidateRaw, candidateGx, candidateGy, candStats
            )
            return max(anchorScore, recentScore)
        }

        // Partially outside the frame: correlate only samples that are actually
        // visible. This avoids the old edge-replication artefact that made an
        // object leaving the frame look like a different object.
        val anchorScore = maskedNcc(anchor, candidateRaw, candidateValid)
        val recentScore = maskedNcc(recent, candidateRaw, candidateValid)
        return max(anchorScore, recentScore)
    }

    private fun fullSimilarity(
        tRaw: FloatArray,
        tGx: FloatArray,
        tGy: FloatArray,
        tStats: FullStats,
        cRaw: FloatArray,
        cGx: FloatArray,
        cGy: FloatArray,
        cStats: FullStats
    ): Float {
        val luma = normalizedDot(tRaw, tStats.lumaMean, tStats.lumaNorm, cRaw, cStats.lumaMean, cStats.lumaNorm)
        val gx = normalizedDot(tGx, tStats.gxMean, tStats.gxNorm, cGx, cStats.gxMean, cStats.gxNorm)
        val gy = normalizedDot(tGy, tStats.gyMean, tStats.gyNorm, cGy, cStats.gyMean, cStats.gyNorm)
        val gradNorm = sqrt(tStats.gxNorm * tStats.gxNorm + tStats.gyNorm * tStats.gyNorm)
        val grad = if (gradNorm < 1e-3f) 0f else {
            val cNorm = sqrt(cStats.gxNorm * cStats.gxNorm + cStats.gyNorm * cStats.gyNorm)
            if (cNorm < 1e-3f) 0f else (gx * tStats.gxNorm + gy * tStats.gyNorm) / gradNorm
        }
        return (luma * 0.78f + grad.coerceIn(-1f, 1f) * 0.22f).coerceIn(-1f, 1f)
    }

    private fun normalizedDot(
        a: FloatArray, aMean: Float, aNorm: Float,
        b: FloatArray, bMean: Float, bNorm: Float
    ): Float {
        val denom = aNorm * bNorm
        if (denom < 1e-4f) return 0f
        var dot = 0f
        for (i in 0 until sampleCount) {
            dot += (a[i] - aMean) * (b[i] - bMean)
        }
        return (dot / denom).coerceIn(-1f, 1f)
    }

    private fun maskedNcc(template: FloatArray, candidate: FloatArray, valid: BooleanArray): Float {
        var tSum = 0f
        var cSum = 0f
        var count = 0
        for (i in 0 until sampleCount) {
            if (!valid[i]) continue
            tSum += template[i]
            cSum += candidate[i]
            count++
        }
        if (count < 2) return 0f
        val tMean = tSum / count
        val cMean = cSum / count
        var dot = 0f
        var tSq = 0f
        var cSq = 0f
        for (i in 0 until sampleCount) {
            if (!valid[i]) continue
            val dt = template[i] - tMean
            val dc = candidate[i] - cMean
            dot += dt * dc
            tSq += dt * dt
            cSq += dc * dc
        }
        val denom = sqrt(tSq) * sqrt(cSq)
        return if (denom < 1e-4f) 0f else (dot / denom).coerceIn(-1f, 1f)
    }

    private fun computeFullStats(raw: FloatArray, gx: FloatArray, gy: FloatArray): FullStats {
        var sum = 0f
        var gxSum = 0f
        var gySum = 0f
        for (i in 0 until sampleCount) {
            sum += raw[i]
            gxSum += gx[i]
            gySum += gy[i]
        }
        val mean = sum / sampleCount
        val gxMean = gxSum / sampleCount
        val gyMean = gySum / sampleCount
        var norm = 0f
        var gxNorm = 0f
        var gyNorm = 0f
        for (i in 0 until sampleCount) {
            val d = raw[i] - mean
            val dx = gx[i] - gxMean
            val dy = gy[i] - gyMean
            norm += d * d
            gxNorm += dx * dx
            gyNorm += dy * dy
        }
        return FullStats(
            mean, sqrt(norm), gxMean, sqrt(gxNorm), gyMean, sqrt(gyNorm)
        )
    }

    private fun computeGradients(raw: FloatArray, gx: FloatArray, gy: FloatArray) {
        val n = templateGridSize
        for (y in 0 until n) {
            val up = max(0, y - 1)
            val down = min(n - 1, y + 1)
            for (x in 0 until n) {
                val left = max(0, x - 1)
                val right = min(n - 1, x + 1)
                val idx = y * n + x
                gx[idx] = (raw[y * n + right] - raw[y * n + left]) * 0.5f
                gy[idx] = (raw[down * n + x] - raw[up * n + x]) * 0.5f
            }
        }
    }

    /**
     * Samples the patch and returns how many grid points fall inside the frame.
     * Points outside are excluded via [valid], never clamped to edge pixels.
     */
    private fun sampleRaw(
        luma: IntArray,
        frameWidth: Int,
        frameHeight: Int,
        cxNorm: Float,
        cyNorm: Float,
        wNorm: Float,
        hNorm: Float,
        out: FloatArray,
        valid: BooleanArray
    ): Int {
        val left = (cxNorm - wNorm * 0.5f) * (frameWidth - 1)
        val top = (cyNorm - hNorm * 0.5f) * (frameHeight - 1)
        val widthPx = wNorm * (frameWidth - 1)
        val heightPx = hNorm * (frameHeight - 1)
        val denom = (templateGridSize - 1).coerceAtLeast(1).toFloat()
        var validCount = 0

        for (gy in 0 until templateGridSize) {
            val pyFloat = top + (gy / denom) * heightPx
            val py = pyFloat.roundToInt()
            val rowInFrame = py in 0 until frameHeight
            val rowOffset = py * frameWidth
            for (gx in 0 until templateGridSize) {
                val px = (left + (gx / denom) * widthPx).roundToInt()
                val idx = gy * templateGridSize + gx
                if (rowInFrame && px in 0 until frameWidth) {
                    out[idx] = luma[rowOffset + px].toFloat()
                    valid[idx] = true
                    validCount++
                } else {
                    valid[idx] = false
                }
            }
        }
        return validCount
    }

    private data class SearchHit(
        val cx: Float,
        val cy: Float,
        val w: Float,
        val h: Float,
        val score: Float,
        val scale: Float,
        val runnerUp: Float,
        val visibility: Float
    )

    private data class FullStats(
        val lumaMean: Float,
        val lumaNorm: Float,
        val gxMean: Float,
        val gxNorm: Float,
        val gyMean: Float,
        val gyNorm: Float
    ) {
        companion object {
            val EMPTY = FullStats(0f, 0f, 0f, 0f, 0f, 0f)
        }
    }

    companion object {
        const val TARGET_RETENTION_MS = OBJECT_TARGET_RETENTION_MS
        const val DEFAULT_UPDATE_INTERVAL_MS = 33L
        const val FULL_VISIBILITY_FRACTION = 0.94f
        const val MIN_VISIBLE_FRACTION = 0.25f

        private const val MIN_BOX_SIZE = 0.06f
        private const val MAX_INITIAL_BOX_SIZE = 0.52f
        private const val KEEP_CONFIDENCE_THRESHOLD = 0.40f
        private const val REACQUIRE_CONFIDENCE_THRESHOLD = 0.54f
        private const val REACQUIRE_MARGIN = 0.045f
        private const val ADAPT_CONFIDENCE_THRESHOLD = 0.72f
        private const val SCALE_HYSTERESIS = 0.008f
        private const val TEMPLATE_ADAPT_RATE = 0.14f
        private const val GLOBAL_SEARCH_INTERVAL_MS = 170L
        private const val CONFIRM_GRACE_MS = 650L
        private const val MAX_REFINED_PEAKS = 3

        private const val PREDICTION_GAIN = 0.65f
        private const val COAST_GAIN = 0.85f
        private const val COAST_VELOCITY_DECAY = 1.15f
        private const val EXTENDED_MIN = -0.75f
        private const val EXTENDED_MAX = 1.75f

        private val LOOKUP_SCALES = floatArrayOf(1f)
        private val GLOBAL_SCALES = floatArrayOf(0.90f, 1f, 1.10f)

        /**
         * Converts ARGB_8888 pixel array into BT.601 luma values in `[0..255]`.
         */
        fun argbToLuma(argb: IntArray, outLuma: IntArray) {
            val count = min(argb.size, outLuma.size)
            for (i in 0 until count) {
                val p = argb[i]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                outLuma[i] = (77 * r + 150 * g + 29 * b) shr 8
            }
        }
    }
}

private fun NormalizedRectF.clippedToUnit(): NormalizedRectF = NormalizedRectF(
    left = left.coerceIn(0f, 1f),
    top = top.coerceIn(0f, 1f),
    right = right.coerceIn(0f, 1f),
    bottom = bottom.coerceIn(0f, 1f)
)
