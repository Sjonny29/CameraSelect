package com.example.cameraselect.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.roundToInt

class VisualObjectTrackerTest {

    private lateinit var tracker: VisualObjectTracker
    private val width = 120
    private val height = 160
    private val objectNormWidth = 0.20f
    private val objectNormHeight = 0.18f
    private var nowMs = 0L

    @Before
    fun setUp() {
        tracker = VisualObjectTracker()
    }

    private fun frame(
        cxNorm: Float?,
        cyNorm: Float = 0.5f,
        brightnessOffset: Int = 0,
        otherObjectCxNorm: Float? = null
    ): IntArray {
        val pixels = IntArray(width * height) { i ->
            val x = i % width
            val y = i / width
            28 + ((x * 3 + y * 5) % 18)
        }
        fun drawObject(cx: Float, cy: Float, patternSeed: Int) {
            val boxW = (objectNormWidth * (width - 1)).roundToInt()
            val boxH = (objectNormHeight * (height - 1)).roundToInt()
            val centerPx = (cx * (width - 1)).roundToInt()
            val centerPy = (cy * (height - 1)).roundToInt()
            val left = centerPx - boxW / 2
            val top = centerPy - boxH / 2
            for (dy in 0 until boxH) {
                val py = top + dy
                if (py !in 0 until height) continue
                for (dx in 0 until boxW) {
                    val px = left + dx
                    if (px !in 0 until width) continue
                    val gx = (dx * 4) / boxW
                    val gy = (dy * 4) / boxH
                    val cell = (gx * 3 + gy * 5 + gx * gy * 7 + patternSeed) % 7
                    pixels[py * width + px] = (135 + cell * 25 + brightnessOffset).coerceIn(0, 255)
                }
            }
        }
        if (cxNorm != null) drawObject(cxNorm, cyNorm, patternSeed = 0)
        if (otherObjectCxNorm != null) drawObject(otherObjectCxNorm, cyNorm, patternSeed = 0)
        return pixels
    }

    private fun boundsAt(cx: Float, cy: Float = 0.5f) = NormalizedRectF(
        left = cx - objectNormWidth * 0.5f,
        top = cy - objectNormHeight * 0.5f,
        right = cx + objectNormWidth * 0.5f,
        bottom = cy + objectNormHeight * 0.5f
    )

    private fun startAt(cx: Float, cy: Float = 0.5f) {
        nowMs = 0L
        assertTrue(tracker.startTracking(frame(cx, cy), width, height, boundsAt(cx, cy), nowMs))
    }

    private fun updateAt(
        cx: Float?,
        timeMs: Long,
        cy: Float = 0.5f,
        brightnessOffset: Int = 0,
        otherCx: Float? = null
    ): VisualTrackResult? {
        nowMs = timeMs
        return tracker.update(frame(cx, cy, brightnessOffset, otherCx), width, height, timeMs)
    }

    @Test
    fun testStartTrackingValidBounds() {
        startAt(0.5f)
        assertTrue(tracker.isTracking)
    }

    @Test
    fun testUpdateTracksStationaryObject() {
        startAt(0.5f)
        val result = updateAt(0.5f, 33L)
        assertNotNull(result)
        assertFalse(result!!.isLost)
        assertTrue(result.isVisible)
        assertTrue(result.confidence > 0.4f)
        assertEquals(0.50f, result.bounds.centerX, 0.04f)
        assertEquals(0.50f, result.bounds.centerY, 0.04f)
    }

    @Test
    fun testTracksMovingObjectAcrossFrame() {
        startAt(0.30f)
        var t = 33L
        for (cx in listOf(0.33f, 0.37f, 0.42f, 0.48f, 0.55f, 0.62f)) {
            val result = updateAt(cx, t)
            assertNotNull(result)
            assertFalse("lost at t=$t", result!!.isLost)
            assertTrue("not visible at t=$t", result.isVisible)
            assertEquals(cx, result.bounds.centerX, 0.045f)
            t += 33L
        }
    }

    @Test
    fun testPartiallyExitedObjectStaysTrackedAndClipsVisibleBounds() {
        startAt(0.5f)
        var t = 33L
        val path = listOf(0.62f, 0.74f, 0.85f, 0.94f, 1.02f)
        var last: VisualTrackResult? = null
        for (cx in path) {
            last = updateAt(cx, t)
            assertNotNull(last)
            assertFalse(last!!.isLost)
            t += 33L
        }
        assertNotNull(last)
        assertTrue("expected partial match, searching=${last!!.isSearching}", last.isVisible)
        assertTrue(last.isPartiallyVisible)
        assertEquals(1f, last.visibleBounds.right, 0.01f)
        assertTrue(last.bounds.right > 1f)
        assertTrue(last.visibleBounds.width < last.bounds.width)
    }

    @Test
    fun testFullExitKeepsTargetAliveAndReacquiresWithinTenSeconds() {
        startAt(0.5f)
        var t = 33L
        // Move off the right edge.
        for (cx in listOf(0.62f, 0.75f, 0.88f, 1.0f)) {
            updateAt(cx, t)
            t += 33L
        }
        // Fully out of frame for 8.5 seconds.
        val endMissing = t + 8_500L
        while (t <= endMissing) {
            val missing = updateAt(null, t)
            assertNotNull(missing)
            assertFalse("target expired too early at t=$t", missing!!.isLost)
            assertTrue(missing.isSearching)
            assertTrue(missing.remainingHoldMs > 0L)
            t += 65L
        }

        // It comes back at a different location. Reacquisition needs two consistent
        // sightings, so allow a couple of frames.
        var reacquired: VisualTrackResult? = null
        repeat(6) {
            reacquired = updateAt(0.30f, t, cy = 0.35f)
            assertFalse(reacquired!!.isLost)
            if (!reacquired!!.isSearching) return@repeat
            t += 65L
        }
        assertNotNull(reacquired)
        assertTrue("did not reacquire; confidence=${reacquired!!.confidence}", reacquired!!.isVisible)
        assertEquals(0.30f, reacquired!!.bounds.centerX, 0.05f)
        assertEquals(0.35f, reacquired!!.bounds.centerY, 0.05f)
    }

    @Test
    fun testExpiresAfterTenSecondsWithoutReappearance() {
        startAt(0.5f)
        // Jump nearly to the deadline with the object absent.
        val beforeDeadline = updateAt(null, 9_900L)
        assertNotNull(beforeDeadline)
        assertFalse(beforeDeadline!!.isLost)
        assertTrue(beforeDeadline.isSearching)

        val expired = updateAt(null, 10_050L)
        assertNotNull(expired)
        assertTrue(expired!!.isLost)
        assertFalse(expired.isVisible)
        assertFalse(tracker.isTracking)
        assertEquals(0L, expired.remainingHoldMs)
    }

    @Test
    fun testExpiresTenSecondsAfterLastConfirmedSightingNotAfterSelection() {
        startAt(0.5f)
        val lastSighting = 500L
        val visible = updateAt(0.5f, lastSighting)
        assertNotNull(visible)
        assertTrue(visible!!.isVisible)

        val before = updateAt(null, lastSighting + 9_900L)
        assertFalse(before!!.isLost)
        assertTrue(before.isSearching)

        val expired = updateAt(null, lastSighting + 10_050L)
        assertTrue(expired!!.isLost)
        assertFalse(tracker.isTracking)
    }

    @Test
    fun testReappearanceJustBeforeDeadlineCanFinishConfirmingAfterIt() {
        startAt(0.5f)
        updateAt(null, 9_850L)

        // First sighting at 9.95s starts a tentative confirmation window.
        val first = updateAt(0.25f, 9_950L)
        assertNotNull(first)
        assertFalse(first!!.isLost)
        assertTrue(first.isSearching)

        // Confirmation arrives after the ten-second mark, but before the grace
        // window closes. It must not be discarded as expired.
        val confirmed = updateAt(0.25f, 10_050L)
        assertNotNull(confirmed)
        assertFalse(confirmed!!.isLost)
        assertTrue(confirmed.isVisible)
        assertEquals(0.25f, confirmed.bounds.centerX, 0.05f)
    }

    @Test
    fun testReacquiresAfterOcclusionAndBrightnessChange() {
        startAt(0.5f)
        var t = 33L
        repeat(15) {
            val r = updateAt(null, t)
            assertFalse(r!!.isLost)
            assertTrue(r.isSearching)
            t += 65L
        }
        // Appears in the same area but noticeably darker.
        var result: VisualTrackResult? = null
        repeat(8) {
            result = updateAt(0.5f, t, brightnessOffset = -28)
            assertFalse(result!!.isLost)
            if (!result!!.isSearching) return@repeat
            t += 65L
        }
        assertNotNull(result)
        assertTrue("confidence=${result!!.confidence}", result!!.isVisible)
    }

    @Test
    fun testAmbiguousLookalikesAreNotAccepted() {
        startAt(0.5f)
        var t = 33L
        for (cx in listOf(0.65f, 0.8f, 0.95f)) {
            updateAt(cx, t)
            t += 33L
        }
        // The target leaves completely first, so the tracker is searching rather
        // than simply continuing to follow a nearby object.
        val missing = updateAt(null, t)
        assertNotNull(missing)
        assertTrue(missing!!.isSearching)
        t += 65L
        // Two identical copies appear. There is no margin over the runner-up, so
        // the tracker must not pick one arbitrarily.
        var result: VisualTrackResult? = null
        repeat(6) {
            result = updateAt(0.25f, t, otherCx = 0.75f)
            assertFalse(result!!.isLost)
            assertTrue("ambiguous candidate must not be accepted", result!!.isSearching)
            t += 180L
        }
        assertNotNull(result)
        assertTrue(result!!.isSearching)
    }

    @Test
    fun testResetClearsTrackingState() {
        startAt(0.5f)
        assertTrue(tracker.isTracking)
        tracker.reset()
        assertFalse(tracker.isTracking)
    }

    @Test
    fun testRefineBoundsAdjustsSize() {
        startAt(0.5f)
        tracker.refineBounds(NormalizedRectF(0.38f, 0.38f, 0.62f, 0.62f))
        assertTrue(tracker.isTracking)
    }
}
