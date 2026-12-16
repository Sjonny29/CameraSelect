package com.example.cameraselect.capture

import android.graphics.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraCoordinateMapperTest {

    private val activeArray = SensorBounds(0, 0, 4000, 3000)

    @Test
    fun testAffineTransform2DInversion() {
        val original = AffineTransform2D(1.2f, 0f, 10f, 0f, 1.2f, 20f)
        val inverted = original.invert()
        assertNotNull(inverted)

        val (px, py) = original.mapPoint(100f, 200f)
        val (backX, backY) = inverted!!.mapPoint(px, py)

        assertEquals(100f, backX, 0.01f)
        assertEquals(200f, backY, 0.01f)
    }

    @Test
    fun testViewPointToSensorMappingStandardOrientation() {
        val mapper = CameraCoordinateMapper(
            viewWidth = 1080,
            viewHeight = 1920,
            viewTransform = AffineTransform2D.IDENTITY,
            surfaceTextureMatrix = null,
            sensorOrientation = 90,
            isFrontCamera = false,
            activeArray = activeArray,
            previewWidth = 1920,
            previewHeight = 1080
        )

        val centerPoint = mapper.viewPointToSensor(540f, 960f)
        assertNotNull(centerPoint)
        assertEquals(2000f, centerPoint!!.first, 5f)
        assertEquals(1500f, centerPoint.second, 5f)
    }

    @Test
    fun testViewNormRectToSensorBounds() {
        val mapper = CameraCoordinateMapper(
            viewWidth = 1080,
            viewHeight = 1920,
            viewTransform = AffineTransform2D.IDENTITY,
            surfaceTextureMatrix = null,
            sensorOrientation = 90,
            isFrontCamera = false,
            activeArray = activeArray,
            previewWidth = 1920,
            previewHeight = 1080
        )

        val normRect = NormalizedRectF(0.2f, 0.3f, 0.8f, 0.7f)
        val bounds = mapper.viewNormRectToSensorBounds(normRect)
        assertNotNull(bounds)
        assertTrue(bounds!!.left >= activeArray.left)
        assertTrue(bounds.right <= activeArray.right)
        assertTrue(bounds.top >= activeArray.top)
        assertTrue(bounds.bottom <= activeArray.bottom)
    }

    @Test
    fun testCreateMeteringRectangle() {
        val sensorRect = Rect(0, 0, 4000, 3000)
        val metering = CameraCoordinateMapper.createMeteringRectangle(sensorRect, 2000f, 1500f, 200)

        assertNotNull(metering)
    }
}
