package com.example.faceblur.core

import com.example.faceblur.model.EditRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceTrackAssociatorTest {
    private fun box(x: Float) = EditRegion(left=x, top=0.2f, right=x+0.1f, bottom=0.4f)

    @Test fun nearbyFramesKeepTheSameTrack() {
        val tracker = FaceTrackAssociator()
        val first = tracker.addFrame(0, listOf(box(0.1f))).single()
        val next = tracker.addFrame(33_000, listOf(box(0.12f))).single()
        assertEquals(first.id, next.id)
        assertEquals(1, tracker.faces().size)
        assertTrue(tracker.selectiveSafe)
    }

    @Test fun shortMissedFrameKeepsTheExistingTrack() {
        val tracker = FaceTrackAssociator()
        val first = tracker.addFrame(0, listOf(box(0.1f))).single()
        tracker.addFrame(250_000, emptyList())
        val reentry = tracker.addFrame(500_000, listOf(box(0.11f))).single()
        assertEquals(first.id, reentry.id)
        assertTrue(tracker.selectiveSafe)
    }

    @Test fun mlKitTrackingIdKeepsAStableIdentityAcrossMovement() {
        val tracker = FaceTrackAssociator()
        val first = tracker.addFrame(0, listOf(box(0.1f)), listOf(9)).single()
        val next = tracker.addFrame(1_000_000, listOf(box(0.45f)), listOf(9)).single()
        assertEquals(first.id, next.id)
        assertEquals(1, tracker.faces().size)
        assertTrue(tracker.selectiveSafe)
    }

    @Test fun briefMissingMlKitTrackingIdKeepsTheNearbyTrack() {
        val tracker = FaceTrackAssociator()
        val first = tracker.addFrame(0, listOf(box(0.1f)), listOf(9)).single()
        val missing = tracker.addFrame(500_000, listOf(box(0.12f))).single()
        val recovered = tracker.addFrame(1_000_000, listOf(box(0.14f)), listOf(9)).single()
        assertEquals(first.id, missing.id)
        assertEquals(first.id, recovered.id)
        assertEquals(1, tracker.faces().size)
    }

    @Test fun differentSimultaneousMlKitIdsStaySeparate() {
        val tracker = FaceTrackAssociator()
        val tracks = tracker.addFrame(0, listOf(box(0.1f), box(0.7f)), listOf(9, 10))
        val next = tracker.addFrame(500_000, listOf(box(0.12f), box(0.72f)), listOf(9, 10))
        assertEquals(tracks.map { it.id }, next.map { it.id })
        assertEquals(2, tracker.faces().size)
    }

    @Test fun newFaceDisablesSelectiveExport() {
        val tracker = FaceTrackAssociator()
        val first = tracker.addFrame(0, listOf(box(0.1f))).single()
        val next = tracker.addFrame(33_000, listOf(box(0.1f), box(0.7f)))
        assertEquals(first.id, next[0].id)
        assertNotEquals(first.id, next[1].id)
        assertFalse(tracker.selectiveSafe)
    }

    @Test fun ambiguousAssociationDisablesSelectiveExport() {
        val tracker = FaceTrackAssociator()
        tracker.addFrame(0, listOf(box(0.1f), box(0.17f)))
        tracker.addFrame(33_000, listOf(box(0.135f), box(0.14f)))
        assertFalse(tracker.selectiveSafe)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOutOfOrderFrames() {
        val tracker = FaceTrackAssociator()
        tracker.addFrame(100, emptyList())
        tracker.addFrame(99, emptyList())
    }
}
