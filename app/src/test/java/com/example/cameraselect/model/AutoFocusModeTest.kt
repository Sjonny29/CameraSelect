package com.example.cameraselect.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class AutoFocusModeTest {

    @Test
    fun verifyAllFourAutoFocusModesExistWithLabelsAndDescriptions() {
        val entries = AutoFocusMode.entries
        assertEquals(4, entries.size)

        val normal = AutoFocusMode.NORMAL
        assertEquals("Normal", normal.label)
        assertNotNull(normal.description)

        val face = AutoFocusMode.FACE_DETECTION
        assertEquals("Face Detection", face.label)
        assertNotNull(face.description)

        val eye = AutoFocusMode.EYE_TRACKING
        assertEquals("Eye Tracking", eye.label)
        assertNotNull(eye.description)

        val obj = AutoFocusMode.OBJECT_DETECTION
        assertEquals("Object Detection", obj.label)
        assertNotNull(obj.description)
    }

    @Test
    fun verifyFromNameParsing() {
        assertEquals(AutoFocusMode.NORMAL, AutoFocusMode.fromName("NORMAL"))
        assertEquals(AutoFocusMode.FACE_DETECTION, AutoFocusMode.fromName("FACE_DETECTION"))
        assertEquals(AutoFocusMode.EYE_TRACKING, AutoFocusMode.fromName("EYE_TRACKING"))
        assertEquals(AutoFocusMode.OBJECT_DETECTION, AutoFocusMode.fromName("OBJECT_DETECTION"))

        // Fallback for invalid or null names
        assertEquals(AutoFocusMode.NORMAL, AutoFocusMode.fromName(null))
        assertEquals(AutoFocusMode.NORMAL, AutoFocusMode.fromName("UNKNOWN"))
    }
}
