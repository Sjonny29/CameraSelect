package com.example.cameraselect.capture

import com.example.cameraselect.model.AutoFocusMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AutoFocusAnalyzerTest {

    private var lastUpdate: AutoFocusAnalyzer.FocusVisionUpdate? = null
    private lateinit var analyzer: AutoFocusAnalyzer

    @Before
    fun setUp() {
        analyzer = AutoFocusAnalyzer { update ->
            lastUpdate = update
        }
    }

    @Test
    fun testModeSwitchingAndReset() {
        analyzer.setMode(AutoFocusMode.OBJECT_DETECTION)
        assertFalse(analyzer.isActivelyTrackingObject())

        analyzer.requestObjectTrackAt(0.5f, 0.5f)
        assertTrue(analyzer.isActivelyTrackingObject())

        analyzer.setMode(AutoFocusMode.FACE_DETECTION)
        assertFalse(analyzer.isActivelyTrackingObject())
    }

    @Test
    fun testRequestObjectTrackAtReturnsValidBox() {
        analyzer.setMode(AutoFocusMode.OBJECT_DETECTION)
        val box = analyzer.requestObjectTrackAt(0.3f, 0.4f)

        assertNotNull(box)
        assertEquals(0.3f, box.centerX, 0.05f)
        assertEquals(0.4f, box.centerY, 0.05f)
        assertTrue(analyzer.isActivelyTrackingObject())
    }

    @Test
    fun testClearObjectTrackingResetsTrackingState() {
        analyzer.setMode(AutoFocusMode.OBJECT_DETECTION)
        analyzer.requestObjectTrackAt(0.5f, 0.5f)
        assertTrue(analyzer.isActivelyTrackingObject())

        analyzer.clearObjectTracking()
        assertFalse(analyzer.isActivelyTrackingObject())
    }

    @Test
    fun testCloseAnalyzer() {
        analyzer.close()
        assertFalse(analyzer.isActivelyTrackingObject())
    }
}
