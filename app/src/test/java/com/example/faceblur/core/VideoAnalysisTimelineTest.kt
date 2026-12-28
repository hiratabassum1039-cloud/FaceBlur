package com.example.faceblur.core

import com.example.faceblur.model.EditRegion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoAnalysisTimelineTest {
    @Test fun interpolatesTheSameTrackBetweenObservedFrames() {
        val id = "track"
        val left = EditRegion(id = id, left = 0.1f, top = 0.2f, right = 0.3f, bottom = 0.5f)
        val right = left.copy(left = 0.5f, right = 0.7f)
        val timeline = VideoAnalysisTimeline.fromSamples(listOf(
            VideoFrameSample(0, listOf(left)), VideoFrameSample(1_000_000, listOf(right))
        ))
        val region = timeline.regionsAt(500_000).single()
        assertEquals(0.3f, region.left, 0.001f)
        assertEquals(0.5f, region.right, 0.001f)
    }

    @Test fun holdsARecentObservationAcrossAShortMissedSample() {
        val face = EditRegion(id = "track", left = 0.2f, top = 0.2f, right = 0.4f, bottom = 0.5f)
        val timeline = VideoAnalysisTimeline.fromSamples(listOf(
            VideoFrameSample(0, listOf(face)), VideoFrameSample(500_000, emptyList())
        ))
        assertEquals(face.id, timeline.regionsAt(300_000).single().id)
        assertTrue(timeline.regionsAt(1_000_000).isEmpty())
    }

    @Test fun trackSummaryUsesRealObservationCountAndTimeBounds() {
        val face = EditRegion(id = "track", left = 0.2f, top = 0.2f, right = 0.4f, bottom = 0.5f)
        val timeline = VideoAnalysisTimeline.fromSamples(listOf(
            VideoFrameSample(1_000_000, listOf(face)),
            VideoFrameSample(1_500_000, listOf(face.copy(left = 0.25f))),
            VideoFrameSample(2_000_000, emptyList()),
            VideoFrameSample(2_500_000, listOf(face.copy(left = 0.3f)))
        ))
        val summary = timeline.trackSummaries().getValue("track")
        assertEquals(1_000_000L, summary.firstSeenUs)
        assertEquals(2_500_000L, summary.lastSeenUs)
        assertEquals(3, summary.observedFrames)
    }
}
