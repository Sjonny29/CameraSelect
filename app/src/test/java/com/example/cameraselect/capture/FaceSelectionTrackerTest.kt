package com.example.cameraselect.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceSelectionTrackerTest {

    private fun obs(
        id: Int,
        cx: Float,
        cy: Float = 0.5f,
        size: Float = 0.18f
    ): FaceObservation {
        val bounds = NormalizedRectF(
            left = cx - size * 0.5f,
            top = cy - size * 0.5f,
            right = cx + size * 0.5f,
            bottom = cy + size * 0.5f
        )
        return FaceObservation(
            detectorId = id,
            bounds = bounds,
            leftEye = NormalizedPointF(cx - size * 0.18f, cy - size * 0.12f),
            rightEye = NormalizedPointF(cx + size * 0.18f, cy - size * 0.12f)
        )
    }

    private fun FaceTrackingSnapshot.faceNear(cx: Float): TrackedFace =
        faces.minBy { kotlin.math.abs(it.bounds.centerX - cx) }

    @Test
    fun testToggleSelectionAndEmptyTap() {
        val tracker = FaceSelectionTracker()
        tracker.update(listOf(obs(1, 0.3f), obs(2, 0.7f)), 1_000L, "hw")

        assertTrue(tracker.toggleSelectionAt(0.3f, 0.5f, 1_000L))
        var snapshot = tracker.snapshot(1_000L)
        assertEquals(1, snapshot.selectedCount)
        assertEquals(1, snapshot.visibleSelectedCount)
        assertEquals(0, snapshot.missingSelectedCount)
        assertTrue(snapshot.faceNear(0.3f).isSelected)
        assertFalse(snapshot.faceNear(0.7f).isSelected)
        assertTrue(snapshot.faceNear(0.3f).isPrimary)

        val revision = snapshot.selectionRevision
        assertFalse(tracker.toggleSelectionAt(0.5f, 0.5f, 1_000L))
        snapshot = tracker.snapshot(1_000L)
        assertEquals(revision, snapshot.selectionRevision)
        assertEquals(1, snapshot.selectedCount)

        // Tapping the same face again deselects it.
        assertTrue(tracker.toggleSelectionAt(0.3f, 0.5f, 1_000L))
        snapshot = tracker.snapshot(1_000L)
        assertEquals(0, snapshot.selectedCount)
        assertTrue(snapshot.selectionRevision > revision)
    }

    @Test
    fun testMultiSelectKeepsOrderedPrimaryAndVisibleSelection() {
        val tracker = FaceSelectionTracker()
        tracker.update(listOf(obs(1, 0.28f), obs(2, 0.72f)), 1_000L, "hw")

        assertTrue(tracker.toggleSelectionAt(0.28f, 0.5f, 1_000L))
        assertTrue(tracker.toggleSelectionAt(0.72f, 0.5f, 1_000L))
        var snapshot = tracker.snapshot(1_000L)
        assertEquals(2, snapshot.selectedCount)
        assertEquals(2, snapshot.visibleSelectedCount)
        // Most recently selected visible face is the primary emphasis anchor.
        assertTrue(snapshot.faceNear(0.72f).isPrimary)
        assertFalse(snapshot.faceNear(0.28f).isPrimary)

        tracker.update(listOf(obs(11, 0.28f), obs(12, 0.72f)), 1_033L, "hw")
        snapshot = tracker.snapshot(1_033L)
        assertEquals(2, snapshot.selectedCount)
        assertTrue(snapshot.faceNear(0.28f).isSelected)
        assertTrue(snapshot.faceNear(0.72f).isSelected)
        assertEquals(snapshot.faceNear(0.72f).id, snapshot.primaryId)
    }

    @Test
    fun testStableIdsAcrossDetectorIdChurnAndBackendSwitch() {
        val tracker = FaceSelectionTracker()
        tracker.update(listOf(obs(1, 0.35f)), 1_000L, "hw")
        val originalId = tracker.snapshot(1_000L).faces.single().id
        assertTrue(tracker.toggleSelectionAt(0.35f, 0.5f, 1_000L))

        // Same backend, detector ID changed.
        var snapshot = tracker.update(listOf(obs(77, 0.36f)), 1_033L, "hw")
        assertEquals(originalId, snapshot.faces.single().id)
        assertTrue(snapshot.faces.single().isSelected)

        // Backend switch to ML Kit with a slightly shifted, smaller box.
        snapshot = tracker.update(listOf(obs(-1, 0.37f, size = 0.15f)), 1_200L, "ml")
        assertEquals(originalId, snapshot.faces.single().id)
        assertTrue(snapshot.faces.single().isSelected)
        assertNotNull(snapshot.faces.single().leftEye)

        // And back to hardware detection.
        snapshot = tracker.update(listOf(obs(3, 0.35f)), 1_400L, "hw")
        assertEquals(originalId, snapshot.faces.single().id)
        assertTrue(snapshot.faces.single().isSelected)
    }

    @Test
    fun testGeometryAssociationBeatsPlaceholderAndSwappedDetectorIds() {
        val tracker = FaceSelectionTracker()
        val first = tracker.update(
            listOf(obs(-1, 0.44f), obs(-1, 0.56f)),
            1_000L,
            "hw"
        )
        val leftId = first.faceNear(0.44f).id
        val rightId = first.faceNear(0.56f).id

        // Detector returns the same observations in reverse order with placeholder IDs.
        val reordered = tracker.update(
            listOf(obs(-1, 0.56f), obs(-1, 0.44f)),
            1_033L,
            "hw"
        )
        assertEquals(leftId, reordered.faceNear(0.44f).id)
        assertEquals(rightId, reordered.faceNear(0.56f).id)

        // Detector IDs get swapped between two nearby faces; geometry must win.
        val swapped = tracker.update(
            listOf(obs(2, 0.44f), obs(1, 0.56f)),
            1_066L,
            "hw"
        )
        assertEquals(leftId, swapped.faceNear(0.44f).id)
        assertEquals(rightId, swapped.faceNear(0.56f).id)
    }

    @Test
    fun testMissingSelectedFaceRetainedDuringWindowAndReacquired() {
        val tracker = FaceSelectionTracker(retentionMs = 10_000L)
        tracker.update(listOf(obs(1, 0.4f)), 0L, "hw")
        val selectedId = tracker.snapshot(0L).faces.single().id
        assertTrue(tracker.toggleSelectionAt(0.4f, 0.5f, 0L))

        // Missing for 6 seconds: count as missing/held, not visible.
        var snapshot = tracker.update(emptyList(), 6_000L, "hw")
        assertTrue(snapshot.faces.isEmpty())
        assertEquals(1, snapshot.selectedCount)
        assertEquals(0, snapshot.visibleSelectedCount)
        assertEquals(1, snapshot.missingSelectedCount)

        // Still inside the 10 s window at 9.9 s.
        snapshot = tracker.update(emptyList(), 9_900L, "hw")
        assertEquals(1, snapshot.missingSelectedCount)

        // Past the retention deadline the hold ends, but the user's selection is
        // still owned by the tracker until explicitly cleared.
        snapshot = tracker.update(emptyList(), 10_050L, "hw")
        assertEquals(1, snapshot.selectedCount)
        assertEquals(0, snapshot.missingSelectedCount)

        // Returning face re-associates to the retained selection identity.
        snapshot = tracker.update(listOf(obs(44, 0.41f)), 10_200L, "hw")
        assertEquals(selectedId, snapshot.faces.single().id)
        assertTrue(snapshot.faces.single().isSelected)
        assertEquals(1, snapshot.visibleSelectedCount)
        assertEquals(0, snapshot.missingSelectedCount)
    }

    @Test
    fun testUnselectedFaceRetentionIsShortAndNewTrackAfterExpiry() {
        val tracker = FaceSelectionTracker(
            retentionMs = 10_000L,
            shortTrackRetentionMs = 900L
        )
        tracker.update(listOf(obs(1, 0.4f)), 0L, "hw")
        val originalId = tracker.snapshot(0L).faces.single().id

        // Brief miss bridges to the same identity.
        val bridged = tracker.update(listOf(obs(5, 0.41f)), 600L, "hw")
        assertEquals(originalId, bridged.faces.single().id)

        // Longer miss drops the unselected track; returning face gets a new ID.
        tracker.update(emptyList(), 2_000L, "hw")
        val returned = tracker.update(listOf(obs(1, 0.4f)), 2_100L, "hw")
        assertNotEquals(originalId, returned.faces.single().id)
    }

    @Test
    fun testUnselectedFacesCannotTakePrimaryEmphasisWhileSelected() {
        val tracker = FaceSelectionTracker()
        tracker.update(
            listOf(obs(1, 0.25f, size = 0.12f), obs(2, 0.75f, size = 0.24f)),
            1_000L,
            "hw"
        )
        // Without selection the largest face is primary.
        var snapshot = tracker.snapshot(1_000L)
        assertTrue(snapshot.faceNear(0.75f).isPrimary)

        assertTrue(tracker.toggleSelectionAt(0.25f, 0.5f, 1_000L))
        snapshot = tracker.snapshot(1_000L)
        assertTrue(snapshot.faceNear(0.25f).isSelected)
        assertTrue(snapshot.faceNear(0.25f).isPrimary)
        assertFalse(snapshot.faceNear(0.75f).isPrimary)

        // If the selected face is missing, the unselected face may still be drawn,
        // but it is not selected and focus policy stays on the missing selection.
        snapshot = tracker.update(listOf(obs(2, 0.75f, size = 0.24f)), 1_100L, "hw")
        assertEquals(1, snapshot.selectedCount)
        assertEquals(0, snapshot.visibleSelectedCount)
        assertEquals(1, snapshot.missingSelectedCount)
        assertFalse(snapshot.faces.single().isSelected)
    }

    @Test
    fun testClearSelectionAndReset() {
        val tracker = FaceSelectionTracker()
        tracker.update(listOf(obs(1, 0.3f), obs(2, 0.7f)), 1_000L, "hw")
        assertTrue(tracker.toggleSelectionAt(0.3f, 0.5f, 1_000L))
        assertTrue(tracker.toggleSelectionAt(0.7f, 0.5f, 1_000L))
        assertTrue(tracker.hasSelection)

        val beforeClear = tracker.snapshot(1_000L).selectionRevision
        tracker.clearSelection()
        var snapshot = tracker.snapshot(1_000L)
        assertFalse(tracker.hasSelection)
        assertEquals(0, snapshot.selectedCount)
        assertTrue(snapshot.selectionRevision > beforeClear)
        assertTrue(snapshot.faces.none { it.isSelected })
        // Duplicate clear is a no-op.
        val afterClear = snapshot.selectionRevision
        tracker.clearSelection()
        assertEquals(afterClear, tracker.snapshot(1_000L).selectionRevision)

        assertTrue(tracker.toggleSelectionAt(0.3f, 0.5f, 1_000L))
        tracker.reset()
        snapshot = tracker.update(listOf(obs(1, 0.3f)), 2_000L, "hw")
        assertEquals(1, snapshot.faces.single().id)
        assertFalse(snapshot.faces.single().isSelected)
        assertEquals(0, snapshot.selectedCount)
        assertEquals(snapshot.faces.single().id, snapshot.primaryId)
        assertNull(tracker.snapshot(3_000L).faces.firstOrNull { it.isSelected })
    }
}
