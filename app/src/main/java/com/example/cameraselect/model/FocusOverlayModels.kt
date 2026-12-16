package com.example.cameraselect.model

import com.example.cameraselect.capture.NormalizedPointF
import com.example.cameraselect.capture.NormalizedRectF

data class DetectedFaceOverlay(
    val id: Int,
    val bounds: NormalizedRectF,
    val leftEye: NormalizedPointF? = null,
    val rightEye: NormalizedPointF? = null,
    val isPrimary: Boolean = false,
    val isSelected: Boolean = false
)

data class TrackedObjectOverlay(
    val bounds: NormalizedRectF,
    val trackingId: Int? = null,
    val label: String? = null,
    val isActiveTarget: Boolean = false,
    val isFocused: Boolean = false,
    val isSearching: Boolean = false,
    val isPartiallyVisible: Boolean = false,
    val remainingHoldMs: Long = 0L
)

data class FocusOverlayState(
    val faces: List<DetectedFaceOverlay> = emptyList(),
    val activeEye: NormalizedPointF? = null,
    val secondaryEye: NormalizedPointF? = null,
    val candidateObjects: List<TrackedObjectOverlay> = emptyList(),
    val trackedObject: TrackedObjectOverlay? = null,
    val isAfLocked: Boolean = false,
    val selectedFaceCount: Int = 0,
    val missingSelectedFaceCount: Int = 0,
    val isHoldingFocus: Boolean = false
) {
    companion object {
        val EMPTY = FocusOverlayState()
    }
}
