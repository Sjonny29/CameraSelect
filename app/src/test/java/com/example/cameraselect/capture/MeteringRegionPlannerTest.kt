package com.example.cameraselect.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MeteringRegionPlannerTest {

    private fun rect(left: Float, top: Float, right: Float, bottom: Float) =
        NormalizedRectF(left, top, right, bottom)

    @Test
    fun testEmptyInvalidAndNonPositiveLimit() {
        assertTrue(MeteringRegionPlanner.plan(emptyList(), 3).isEmpty())
        assertTrue(MeteringRegionPlanner.plan(listOf(rect(0.1f, 0.1f, 0.3f, 0.3f)), 0).isEmpty())
        assertTrue(MeteringRegionPlanner.plan(listOf(rect(0.1f, 0.1f, 0.3f, 0.3f)), -2).isEmpty())

        // Zero-area, inverted and degenerate rectangles are dropped.
        val invalid = listOf(
            rect(0.2f, 0.2f, 0.2f, 0.5f),
            rect(0.4f, 0.4f, 0.3f, 0.6f),
            rect(0.1f, 0.1f, 0.5f, 0.10001f)
        )
        assertTrue(MeteringRegionPlanner.plan(invalid, 2).isEmpty())
    }

    @Test
    fun testRegionsFitWithinLimitAreReturnedUnchangedInOrder() {
        val regions = listOf(
            rect(0.1f, 0.1f, 0.3f, 0.3f),
            rect(0.6f, 0.2f, 0.9f, 0.5f),
            rect(0.4f, 0.6f, 0.5f, 0.8f)
        )
        val planned = MeteringRegionPlanner.plan(regions, 3)
        assertEquals(regions, planned)

        val withSpareSlots = MeteringRegionPlanner.plan(regions, 5)
        assertEquals(regions, withSpareSlots)
    }

    @Test
    fun testSingleRegionLimitMergesAllIntoUnion() {
        val regions = listOf(
            rect(0.1f, 0.2f, 0.3f, 0.4f),
            rect(0.5f, 0.1f, 0.7f, 0.5f),
            rect(0.4f, 0.6f, 0.9f, 0.8f)
        )
        val planned = MeteringRegionPlanner.plan(regions, 1)
        assertEquals(listOf(rect(0.1f, 0.1f, 0.9f, 0.8f)), planned)
    }

    @Test
    fun testExcessRegionsMergeIntoUnionKeepingEarlierSlots() {
        val regions = listOf(
            rect(0.1f, 0.1f, 0.25f, 0.25f),
            rect(0.40f, 0.20f, 0.55f, 0.35f),
            rect(0.60f, 0.50f, 0.75f, 0.65f),
            rect(0.70f, 0.40f, 0.90f, 0.55f)
        )
        val planned = MeteringRegionPlanner.plan(regions, 2)
        assertEquals(2, planned.size)
        assertEquals(regions[0], planned[0])
        assertEquals(rect(0.40f, 0.20f, 0.90f, 0.65f), planned[1])
    }

    @Test
    fun testFilteredInvalidRegionsStillPlanWithinLimit() {
        val regions = listOf(
            rect(0.1f, 0.1f, 0.2f, 0.2f),
            rect(0.5f, 0.5f, 0.5f, 0.8f),
            rect(0.6f, 0.6f, 0.8f, 0.8f)
        )
        val planned = MeteringRegionPlanner.plan(regions, 2)
        assertEquals(listOf(regions[0], regions[2]), planned)
    }
}
