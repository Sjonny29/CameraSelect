package com.example.cameraselect.model

/**
 * AutoFocus behavior mode selected in the settings menu.
 *
 * - [NORMAL]: Standard continuous autofocus with tap-to-focus lock.
 * - [FACE_DETECTION]: Detects faces and prioritizes them for AF/AE metering.
 * - [EYE_TRACKING]: Tracks detected eyes and locks AF tightly on the active eye.
 * - [OBJECT_DETECTION]: Detects objects and lets the user tap any object to
 *   continuously track and keep it in focus as it moves.
 */
enum class AutoFocusMode(
    val label: String,
    val description: String
) {
    NORMAL(
        label = "Normal",
        description = "Standard continuous autofocus with tap-to-focus"
    ),
    FACE_DETECTION(
        label = "Face Detection",
        description = "Automatically tracks and focuses on faces"
    ),
    EYE_TRACKING(
        label = "Eye Tracking",
        description = "Focuses tightly on detected eyes"
    ),
    OBJECT_DETECTION(
        label = "Object Detection",
        description = "Tap an object to track and keep it in focus"
    );

    companion object {
        fun fromName(name: String?): AutoFocusMode =
            entries.firstOrNull { it.name == name } ?: NORMAL
    }
}
