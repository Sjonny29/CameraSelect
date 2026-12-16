package com.example.cameraselect.capture

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.example.cameraselect.model.AutoFocusMode
import com.example.cameraselect.model.DetectedFaceOverlay
import com.example.cameraselect.model.TrackedObjectOverlay
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import com.google.mlkit.vision.objects.DetectedObject
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.ObjectDetector
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Coordinates frame-based tracking for [AutoFocusMode.OBJECT_DETECTION] and
 * provides ML Kit fallback detections for [AutoFocusMode.FACE_DETECTION] and
 * [AutoFocusMode.EYE_TRACKING] when Camera2 hardware face/eye metadata is
 * unavailable on a given lens.
 */
class AutoFocusAnalyzer(
    private val onVisionResult: (FocusVisionUpdate) -> Unit
) {
    data class FocusVisionUpdate(
        val mode: AutoFocusMode,
        val faces: List<DetectedFaceOverlay> = emptyList(),
        val activeEye: NormalizedPointF? = null,
        val secondaryEye: NormalizedPointF? = null,
        val candidateObjects: List<TrackedObjectOverlay> = emptyList(),
        val trackedObject: TrackedObjectOverlay? = null,
        val targetAfRect: NormalizedRectF? = null,
        val targetAeRect: NormalizedRectF? = null,
        val targetLost: Boolean = false
    )

    private val executor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "AutoFocusAnalyzer").apply { isDaemon = true }
    }

    private val isProcessing = AtomicBoolean(false)
    @Volatile private var isClosed = false
    @Volatile private var currentMode = AutoFocusMode.NORMAL
    @Volatile private var hardwareProvidesFaces = false
    @Volatile private var hardwareProvidesEyes = false
    @Volatile private var lastSubmitTimeMs = 0L

    private var captureBitmap: Bitmap? = null
    private var argbBuffer: IntArray = IntArray(0)
    private var lumaBuffer: IntArray = IntArray(0)

    private val tracker = VisualObjectTracker()
    private val stateLock = Any()
    private var pendingTrackTap: NormalizedPointF? = null
    private var linkedTrackingId: Int? = null
    private var linkedLabel: String? = null
    private var lastCandidates: List<TrackedObjectOverlay> = emptyList()
    private var lastMlKitObjectCheckMs = 0L

    private val faceDetector: FaceDetector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setMinFaceSize(0.12f)
            .build()
        FaceDetection.getClient(options)
    }

    private val objectDetector: ObjectDetector by lazy {
        val options = ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableMultipleObjects()
            .build()
        ObjectDetection.getClient(options)
    }

    fun setMode(mode: AutoFocusMode) {
        if (currentMode == mode) return
        currentMode = mode
        resetTrackingState()
    }

    fun setHardwareCapabilities(providesFaces: Boolean, providesEyes: Boolean) {
        hardwareProvidesFaces = providesFaces
        hardwareProvidesEyes = providesEyes
    }

    fun resetTrackingState() {
        synchronized(stateLock) {
            tracker.reset()
            pendingTrackTap = null
            linkedTrackingId = null
            linkedLabel = null
            lastCandidates = emptyList()
        }
    }

    fun requestObjectTrackAt(normX: Float, normY: Float): NormalizedRectF {
        val clampedX = normX.coerceIn(0.05f, 0.95f)
        val clampedY = normY.coerceIn(0.05f, 0.95f)
        val initialBox = synchronized(stateLock) {
            val hit = lastCandidates.firstOrNull {
                it.bounds.contains(clampedX, clampedY, padding = 0.025f)
            }
            linkedTrackingId = hit?.trackingId
            linkedLabel = hit?.label
            pendingTrackTap = NormalizedPointF(clampedX, clampedY)
            if (hit != null) {
                clampTrackingBox(hit.bounds)
            } else {
                defaultBoxAround(clampedX, clampedY)
            }
        }
        return initialBox
    }

    fun clearObjectTracking() {
        synchronized(stateLock) {
            tracker.reset()
            pendingTrackTap = null
            linkedTrackingId = null
            linkedLabel = null
        }
    }

    fun isActivelyTrackingObject(): Boolean = synchronized(stateLock) {
        tracker.isTracking || pendingTrackTap != null
    }

    /**
     * Called on the UI thread when `TextureView.onSurfaceTextureUpdated` fires.
     * Returns true if a frame was captured and dispatched for background analysis.
     */
    fun maybeCaptureAndAnalyze(
        viewWidth: Int,
        viewHeight: Int,
        bitmapProvider: (Bitmap) -> Unit
    ): Boolean {
        if (isClosed || viewWidth <= 0 || viewHeight <= 0) return false
        val mode = currentMode
        if (!needsFrameSampling(mode)) return false

        val now = SystemClock.elapsedRealtime()
        val hasPendingTap = synchronized(stateLock) { pendingTrackTap != null }
        val intervalMs = when (mode) {
            AutoFocusMode.OBJECT_DETECTION ->
                if (tracker.isTracking) TRACKING_INTERVAL_MS else CANDIDATE_INTERVAL_MS
            AutoFocusMode.EYE_TRACKING -> EYE_FALLBACK_INTERVAL_MS
            AutoFocusMode.FACE_DETECTION -> FACE_FALLBACK_INTERVAL_MS
            AutoFocusMode.NORMAL -> Long.MAX_VALUE
        }
        if (!hasPendingTap && now - lastSubmitTimeMs < intervalMs) return false
        if (!isProcessing.compareAndSet(false, true)) return false

        lastSubmitTimeMs = now
        val targetW = ANALYSIS_WIDTH
        val targetH = ((ANALYSIS_WIDTH.toFloat() * viewHeight) / viewWidth)
            .toInt()
            .coerceIn(120, 480)

        val bmp = captureBitmap?.takeIf {
            !it.isRecycled && it.width == targetW && it.height == targetH
        } ?: Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888).also {
            captureBitmap = it
        }

        try {
            bitmapProvider(bmp)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to capture preview bitmap", e)
            isProcessing.set(false)
            return false
        }

        executor.execute {
            try {
                if (!isClosed) {
                    processFrame(bmp, mode, now)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error analyzing focus frame", e)
            } finally {
                isProcessing.set(false)
            }
        }
        return true
    }

    private fun needsFrameSampling(mode: AutoFocusMode): Boolean = when (mode) {
        AutoFocusMode.NORMAL -> false
        AutoFocusMode.FACE_DETECTION -> !hardwareProvidesFaces
        AutoFocusMode.EYE_TRACKING -> !hardwareProvidesEyes
        AutoFocusMode.OBJECT_DETECTION -> true
    }

    private fun processFrame(bitmap: Bitmap, mode: AutoFocusMode, nowMs: Long) {
        when (mode) {
            AutoFocusMode.NORMAL -> Unit
            AutoFocusMode.FACE_DETECTION -> analyzeFacesWithMlKit(bitmap, eyeMode = false)
            AutoFocusMode.EYE_TRACKING -> analyzeFacesWithMlKit(bitmap, eyeMode = true)
            AutoFocusMode.OBJECT_DETECTION -> analyzeObjectsAndTrack(bitmap, nowMs)
        }
    }

    private fun analyzeFacesWithMlKit(bitmap: Bitmap, eyeMode: Boolean) {
        val faces = try {
            Tasks.await(faceDetector.process(InputImage.fromBitmap(bitmap, 0)), 500, TimeUnit.MILLISECONDS)
        } catch (e: Exception) {
            Log.w(TAG, "ML Kit face detection failed", e)
            return
        }

        if (isClosed || currentMode != (if (eyeMode) AutoFocusMode.EYE_TRACKING else AutoFocusMode.FACE_DETECTION)) {
            return
        }

        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        val mapped = faces.mapIndexed { idx, face ->
            val box = face.boundingBox
            val normBounds = NormalizedRectF(
                left = (box.left / w).coerceIn(0f, 1f),
                top = (box.top / h).coerceIn(0f, 1f),
                right = (box.right / w).coerceIn(0f, 1f),
                bottom = (box.bottom / h).coerceIn(0f, 1f)
            )
            val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position?.let {
                NormalizedPointF((it.x / w).coerceIn(0f, 1f), (it.y / h).coerceIn(0f, 1f))
            }
            val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position?.let {
                NormalizedPointF((it.x / w).coerceIn(0f, 1f), (it.y / h).coerceIn(0f, 1f))
            }
            DetectedFaceOverlay(
                id = face.trackingId ?: idx,
                bounds = normBounds,
                leftEye = leftEye,
                rightEye = rightEye,
                isPrimary = false,
                isSelected = false
            )
        }

        // Face selection, identity, eye choice and multi-zone metering are owned by
        // the shared face policy in the session holder, so hardware and ML Kit
        // detections behave identically. The analyzer only reports raw detections.
        onVisionResult(
            FocusVisionUpdate(
                mode = if (eyeMode) AutoFocusMode.EYE_TRACKING else AutoFocusMode.FACE_DETECTION,
                faces = mapped
            )
        )
    }

    private fun analyzeObjectsAndTrack(bitmap: Bitmap, nowMs: Long) {
        val w = bitmap.width
        val h = bitmap.height
        val pixelCount = w * h
        if (argbBuffer.size < pixelCount) {
            argbBuffer = IntArray(pixelCount)
            lumaBuffer = IntArray(pixelCount)
        }
        bitmap.getPixels(argbBuffer, 0, w, 0, 0, w, h)
        VisualObjectTracker.argbToLuma(argbBuffer, lumaBuffer)

        // Periodically run ML Kit Object Detection for candidate boxes (and box scale hints)
        var candidates = synchronized(stateLock) { lastCandidates }
        val shouldRunMlKitObjects = (nowMs - lastMlKitObjectCheckMs >= CANDIDATE_INTERVAL_MS)
        if (shouldRunMlKitObjects) {
            lastMlKitObjectCheckMs = nowMs
            val detected = try {
                Tasks.await(objectDetector.process(InputImage.fromBitmap(bitmap, 0)), 400, TimeUnit.MILLISECONDS)
            } catch (e: Exception) {
                Log.w(TAG, "ML Kit object detection failed", e)
                null
            }
            if (detected != null) {
                candidates = mapDetectedObjects(detected, w.toFloat(), h.toFloat())
                synchronized(stateLock) {
                    lastCandidates = candidates
                }
            }
        }

        if (isClosed || currentMode != AutoFocusMode.OBJECT_DETECTION) return

        var trackedOverlay: TrackedObjectOverlay? = null
        var targetAfRect: NormalizedRectF? = null
        var targetAeRect: NormalizedRectF? = null
        var lost = false

        synchronized(stateLock) {
            val tap = pendingTrackTap
            if (tap != null) {
                pendingTrackTap = null
                val snapped = candidates.firstOrNull {
                    it.bounds.contains(tap.x, tap.y, padding = 0.025f)
                }
                val initialBounds = if (snapped != null) {
                    linkedTrackingId = snapped.trackingId
                    linkedLabel = snapped.label
                    clampTrackingBox(snapped.bounds)
                } else {
                    linkedTrackingId = null
                    linkedLabel = null
                    defaultBoxAround(tap.x, tap.y)
                }
                if (tracker.startTracking(lumaBuffer, w, h, initialBounds, nowMs)) {
                    trackedOverlay = TrackedObjectOverlay(
                        bounds = initialBounds,
                        trackingId = linkedTrackingId,
                        label = linkedLabel,
                        isActiveTarget = true,
                        isFocused = false,
                        isSearching = false,
                        remainingHoldMs = OBJECT_TARGET_RETENTION_MS
                    )
                    targetAfRect = initialBounds
                    targetAeRect = initialBounds
                }
            } else if (tracker.isTracking) {
                val trackResult = tracker.update(lumaBuffer, w, h, nowMs)
                if (trackResult != null) {
                    if (trackResult.isLost) {
                        lost = true
                        linkedTrackingId = null
                        linkedLabel = null
                    } else {
                        // Gently align box scale if ML Kit still sees the linked object overlapping
                        val match = linkedTrackingId?.let { id ->
                            candidates.firstOrNull { it.trackingId == id }
                        }
                        if (!trackResult.isSearching &&
                            match != null &&
                            overlapFraction(trackResult.visibleBounds, match.bounds) > 0.35f
                        ) {
                            tracker.refineBounds(clampTrackingBox(match.bounds))
                        }
                        val visible = trackResult.visibleBounds
                        val hasVisibleArea = visible.width > 0.002f && visible.height > 0.002f
                        trackedOverlay = TrackedObjectOverlay(
                            // While searching there is no reliable box to draw at the
                            // old location; the overlay shows a retained-target chip instead.
                            bounds = if (trackResult.isSearching) visible else visible,
                            trackingId = linkedTrackingId,
                            label = linkedLabel,
                            isActiveTarget = true,
                            isFocused = trackResult.isVisible,
                            isSearching = trackResult.isSearching,
                            isPartiallyVisible = trackResult.isPartiallyVisible,
                            remainingHoldMs = trackResult.remainingHoldMs
                        )
                        if (trackResult.isVisible && hasVisibleArea) {
                            // Meter only the visible part of a partially exited object.
                            targetAfRect = visible
                            targetAeRect = visible
                        }
                    }
                }
            }
        }

        val active = trackedOverlay
        onVisionResult(
            FocusVisionUpdate(
                mode = AutoFocusMode.OBJECT_DETECTION,
                candidateObjects = if (active == null) candidates else emptyList(),
                trackedObject = active,
                targetAfRect = targetAfRect,
                targetAeRect = targetAeRect,
                targetLost = lost
            )
        )
    }

    private fun mapDetectedObjects(
        detected: List<DetectedObject>,
        width: Float,
        height: Float
    ): List<TrackedObjectOverlay> = detected.mapNotNull { obj ->
        val box = obj.boundingBox
        val rect = NormalizedRectF(
            left = (box.left / width).coerceIn(0f, 1f),
            top = (box.top / height).coerceIn(0f, 1f),
            right = (box.right / width).coerceIn(0f, 1f),
            bottom = (box.bottom / height).coerceIn(0f, 1f)
        )
        if (rect.width < 0.05f || rect.height < 0.05f || (rect.width > 0.92f && rect.height > 0.92f)) {
            null
        } else {
            TrackedObjectOverlay(
                bounds = rect,
                trackingId = obj.trackingId,
                label = obj.labels.maxByOrNull { it.confidence }?.text,
                isActiveTarget = false
            )
        }
    }

    private fun defaultBoxAround(cx: Float, cy: Float): NormalizedRectF {
        val halfW = 0.09f
        val halfH = 0.08f
        return NormalizedRectF(
            left = (cx - halfW).coerceIn(0f, 1f - halfW * 2f),
            top = (cy - halfH).coerceIn(0f, 1f - halfH * 2f),
            right = (cx + halfW).coerceIn(halfW * 2f, 1f),
            bottom = (cy + halfH).coerceIn(halfH * 2f, 1f)
        )
    }

    private fun clampTrackingBox(bounds: NormalizedRectF): NormalizedRectF {
        val w = bounds.width.coerceIn(0.10f, 0.48f)
        val h = bounds.height.coerceIn(0.10f, 0.48f)
        val cx = bounds.centerX.coerceIn(w * 0.5f, 1f - w * 0.5f)
        val cy = bounds.centerY.coerceIn(h * 0.5f, 1f - h * 0.5f)
        return NormalizedRectF(
            left = cx - w * 0.5f,
            top = cy - h * 0.5f,
            right = cx + w * 0.5f,
            bottom = cy + h * 0.5f
        )
    }

    private fun overlapFraction(a: NormalizedRectF, b: NormalizedRectF): Float {
        val ix = max(0f, min(a.right, b.right) - max(a.left, b.left))
        val iy = max(0f, min(a.bottom, b.bottom) - max(a.top, b.top))
        val inter = ix * iy
        val minArea = min(a.width * a.height, b.width * b.height)
        return if (minArea <= 1e-6f) 0f else inter / minArea
    }

    fun close() {
        if (isClosed) return
        isClosed = true
        resetTrackingState()
        executor.execute {
            try { faceDetector.close() } catch (_: Exception) {}
            try { objectDetector.close() } catch (_: Exception) {}
        }
        executor.shutdown()
    }

    companion object {
        private const val TAG = "AutoFocusAnalyzer"
        private const val ANALYSIS_WIDTH = 216
        private const val TRACKING_INTERVAL_MS = 65L
        private const val CANDIDATE_INTERVAL_MS = 180L
        private const val EYE_FALLBACK_INTERVAL_MS = 100L
        private const val FACE_FALLBACK_INTERVAL_MS = 130L
    }
}
