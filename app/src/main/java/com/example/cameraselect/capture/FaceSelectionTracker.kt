package com.example.cameraselect.capture

import kotlin.math.hypot
import kotlin.math.max

data class FaceObservation(
    /** Detector-local ID. It may change between frames or detection backends. */
    val detectorId: Int,
    val bounds: NormalizedRectF,
    val leftEye: NormalizedPointF? = null,
    val rightEye: NormalizedPointF? = null
)

data class TrackedFace(
    /** Stable selection identity owned by this tracker, not by a detector. */
    val id: Int,
    val bounds: NormalizedRectF,
    val leftEye: NormalizedPointF? = null,
    val rightEye: NormalizedPointF? = null,
    val isSelected: Boolean = false,
    /** The focus/eye emphasis anchor. All selected faces still contribute metering regions. */
    val isPrimary: Boolean = false
)

data class FaceTrackingSnapshot(
    val faces: List<TrackedFace> = emptyList(),
    val selectedCount: Int = 0,
    val visibleSelectedCount: Int = 0,
    val missingSelectedCount: Int = 0,
    val primaryId: Int? = null,
    val selectionRevision: Int = 0
)

/**
 * Shared face identity, selection and retention policy used by both hardware face
 * detection and the ML Kit fallback. Selection is attached to a stable track rather
 * than to the screen coordinate that happened to contain a face when it was tapped.
 */
class FaceSelectionTracker(
    private val retentionMs: Long = OBJECT_TARGET_RETENTION_MS,
    private val shortTrackRetentionMs: Long = 900L
) {
    private data class Track(
        var id: Int,
        var bounds: NormalizedRectF,
        var leftEye: NormalizedPointF?,
        var rightEye: NormalizedPointF?,
        var lastSeenMs: Long,
        var selected: Boolean = false,
        var selectionOrder: Long = 0L,
        var detectorSource: String? = null,
        var detectorId: Int? = null
    )

    private val tracks = mutableListOf<Track>()
    private var nextTrackId = 1
    private var selectionClock = 0L
    private var selectionRevision = 0
    private var lastFrameMs = 0L
    private var hasFrame = false
    private var lastSource: String? = null

    val hasSelection: Boolean get() = tracks.any { it.selected }

    /** Associates fresh observations with stable tracks and returns the current overlay view. */
    @Synchronized
    fun update(
        observations: List<FaceObservation>,
        nowMs: Long,
        source: String
    ): FaceTrackingSnapshot {
        lastFrameMs = nowMs
        hasFrame = true
        val sourceChanged = lastSource != null && lastSource != source
        lastSource = source

        expireShortLivedTracks(nowMs)
        val matchedTracks = mutableSetOf<Track>()
        val handledObs = BooleanArray(observations.size)

        // Geometry association preserves identity across detector ID churn and when
        // switching between hardware detection and ML Kit fallback. Detector IDs are
        // only a tie-breaker: they can be placeholders (negative) or get reassigned
        // between nearby faces, so they must never override clear geometric evidence.
        val pairs = mutableListOf<Triple<Int, Int, Float>>()
        for ((oi, obs) in observations.withIndex()) {
            for ((ti, track) in tracks.withIndex()) {
                val exactSameSource = obs.detectorId >= 0 &&
                    track.detectorSource == source &&
                    track.detectorId == obs.detectorId
                val baseCost = associationCost(track.bounds, obs.bounds)
                val cost = if (baseCost != null) {
                    var c = baseCost
                    // A backend switch can shift boxes slightly; do not make that
                    // harder than ordinary frame-to-frame association.
                    if (sourceChanged) c *= 0.9f
                    if (exactSameSource) c *= 0.55f
                    c
                } else if (exactSameSource &&
                    isPlausibleContinuation(track.bounds, obs.bounds)
                ) {
                    0.9f
                } else {
                    continue
                }
                pairs += Triple(oi, ti, cost)
            }
        }
        pairs.sortBy { it.third }
        for ((oi, ti, _) in pairs) {
            if (handledObs[oi]) continue
            val track = tracks[ti]
            if (track in matchedTracks) continue
            val obs = observations[oi]
            applyObservation(track, obs, nowMs, source)
            matchedTracks += track
            handledObs[oi] = true
        }

        for ((oi, obs) in observations.withIndex()) {
            if (handledObs[oi]) continue
            val track = Track(
                id = nextTrackId++,
                bounds = obs.bounds,
                leftEye = obs.leftEye,
                rightEye = obs.rightEye,
                lastSeenMs = nowMs,
                detectorSource = source,
                detectorId = obs.detectorId
            )
            tracks += track
            matchedTracks += track
        }

        return snapshot(nowMs)
    }

    /**
     * Toggles the face under a normalized preview tap. Returns true only when the tap
     * actually hit a currently visible face; empty-space taps leave selection alone.
     */
    @Synchronized
    fun toggleSelectionAt(x: Float, y: Float, nowMs: Long, padding: Float = 0.025f): Boolean {
        if (!hasFrame) return false
        val hit = tracks
            .asSequence()
            .filter { it.lastSeenMs == lastFrameMs }
            .filter { it.bounds.contains(x, y, padding) }
            .minByOrNull { it.bounds.width * it.bounds.height }
            ?: return false

        hit.selected = !hit.selected
        if (hit.selected) {
            hit.selectionOrder = ++selectionClock
        }
        selectionRevision++
        return true
    }

    @Synchronized
    fun clearSelection() {
        if (tracks.none { it.selected }) return
        for (track in tracks) {
            track.selected = false
            track.selectionOrder = 0L
        }
        selectionRevision++
        tracks.removeAll { it.lastSeenMs != lastFrameMs }
    }

    @Synchronized
    fun snapshot(nowMs: Long = lastFrameMs): FaceTrackingSnapshot {
        val visible = if (hasFrame) tracks.filter { it.lastSeenMs == lastFrameMs } else emptyList()
        val selectedVisible = visible.filter { it.selected }
        val selectedTracks = tracks.filter { it.selected }
        val missingSelected = selectedTracks.filter { track ->
            track.lastSeenMs != lastFrameMs && nowMs - track.lastSeenMs <= retentionMs
        }

        val primaryTrack = selectedVisible.maxByOrNull { it.selectionOrder }
            ?: visible.maxByOrNull { it.bounds.width * it.bounds.height }
        val primaryId = primaryTrack?.id

        return FaceTrackingSnapshot(
            faces = visible.map { track ->
                TrackedFace(
                    id = track.id,
                    bounds = track.bounds,
                    leftEye = track.leftEye,
                    rightEye = track.rightEye,
                    isSelected = track.selected,
                    isPrimary = track.id == primaryId
                )
            },
            selectedCount = selectedTracks.size,
            visibleSelectedCount = selectedVisible.size,
            missingSelectedCount = missingSelected.size,
            primaryId = primaryId,
            selectionRevision = selectionRevision
        )
    }

    @Synchronized
    fun reset() {
        tracks.clear()
        nextTrackId = 1
        selectionClock = 0L
        selectionRevision++
        lastFrameMs = 0L
        hasFrame = false
        lastSource = null
    }

    private fun applyObservation(
        track: Track,
        obs: FaceObservation,
        nowMs: Long,
        source: String
    ) {
        track.bounds = obs.bounds
        track.leftEye = obs.leftEye
        track.rightEye = obs.rightEye
        track.lastSeenMs = nowMs
        track.detectorSource = source
        track.detectorId = obs.detectorId
    }

    private fun expireShortLivedTracks(nowMs: Long) {
        // Selected tracks stay in memory until explicitly deselected so selection can
        // survive an interruption. Unselected tracks only bridge brief detector misses.
        tracks.removeAll { track ->
            !track.selected && nowMs - track.lastSeenMs > shortTrackRetentionMs
        }
    }

    private fun isPlausibleContinuation(a: NormalizedRectF, b: NormalizedRectF): Boolean {
        val distance = hypot(a.centerX - b.centerX, a.centerY - b.centerY)
        val maxDistance = max(0.22f, minOf(a.width, a.height, b.width, b.height) * 1.25f)
        return distance <= maxDistance
    }

    /**
     * Returns null when the observation is too far from the track to be a plausible
     * continuation. Lower is a better match.
     */
    private fun associationCost(track: NormalizedRectF, obs: NormalizedRectF): Float? {
        val interW = max(0f, minOf(track.right, obs.right) - maxOf(track.left, obs.left))
        val interH = max(0f, minOf(track.bottom, obs.bottom) - maxOf(track.top, obs.top))
        val inter = interW * interH
        val union = track.width * track.height + obs.width * obs.height - inter
        val iou = if (union > 1e-6f) inter / union else 0f
        val centerDistance = hypot(track.centerX - obs.centerX, track.centerY - obs.centerY)
        val scale = max(0.16f, maxOf(track.width, track.height, obs.width, obs.height) * 1.15f)

        if (iou >= 0.04f) return (1f - iou).coerceIn(0f, 1f)
        if (centerDistance <= scale) return (centerDistance / scale).coerceIn(0f, 1f)
        return null
    }
}
