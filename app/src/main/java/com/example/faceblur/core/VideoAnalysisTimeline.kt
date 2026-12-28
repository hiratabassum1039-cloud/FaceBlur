package com.example.faceblur.core

import com.example.faceblur.model.EditRegion
import org.json.JSONObject
import java.io.File

data class VideoFrameSample(val timeUs: Long, val regions: List<EditRegion>)
data class VideoAnalysisMetadata(val width: Int, val height: Int, val rotation: Int, val durationUs: Long)
data class VideoTrackSummary(val id: String, val firstSeenUs: Long, val lastSeenUs: Long, val observedFrames: Int)

/** Sparse ML observations are interpolated only across short gaps during video export. */
class VideoAnalysisTimeline private constructor(
    private val samples: List<VideoFrameSample>,
    val metadata: VideoAnalysisMetadata? = null
) {
    fun regionsAt(timeUs: Long): List<EditRegion> {
        if (samples.isEmpty()) return emptyList()
        val before = samples.lastOrNull { it.timeUs <= timeUs }
        val after = samples.firstOrNull { it.timeUs >= timeUs }
        if (before == null) return after?.takeIf { it.timeUs - timeUs <= MAX_HOLD_GAP_US }
            ?.regions?.map { it.copy(timeUs = timeUs) }.orEmpty()
        if (after == null) return before.takeIf { timeUs - it.timeUs <= MAX_HOLD_GAP_US }
            ?.regions?.map { it.copy(timeUs = timeUs) }.orEmpty()
        if (before.timeUs == after.timeUs) return before.regions.map { it.copy(timeUs = timeUs) }

        val gap = after.timeUs - before.timeUs
        val left = before.regions.associateBy { it.id }
        val right = after.regions.associateBy { it.id }
        val fraction = if (gap <= MAX_INTERPOLATION_GAP_US) (timeUs - before.timeUs).toFloat() / gap else 0f
        val result = mutableListOf<EditRegion>()
        for (id in left.keys + right.keys) {
            val a = left[id]
            val b = right[id]
            when {
                a != null && b != null && gap <= MAX_INTERPOLATION_GAP_US -> result += a.copy(
                    left = lerp(a.left, b.left, fraction), top = lerp(a.top, b.top, fraction),
                    right = lerp(a.right, b.right, fraction), bottom = lerp(a.bottom, b.bottom, fraction),
                    timeUs = timeUs
                )
                a != null && timeUs - before.timeUs <= MAX_HOLD_GAP_US -> result += a.copy(timeUs = timeUs)
                b != null && after.timeUs - timeUs <= MAX_HOLD_GAP_US -> result += b.copy(timeUs = timeUs)
            }
        }
        return result
    }

    /** Counts only real sampled observations and reports the actual first and last sightings. */
    fun trackSummaries(): Map<String, VideoTrackSummary> {
        data class Accumulator(var first: Long, var last: Long, var count: Int)
        val tracks = linkedMapOf<String, Accumulator>()
        for (sample in samples) {
            for (region in sample.regions.distinctBy { it.id }) {
                val current = tracks[region.id]
                if (current == null) tracks[region.id] = Accumulator(sample.timeUs, sample.timeUs, 1)
                else {
                    current.first = minOf(current.first, sample.timeUs)
                    current.last = maxOf(current.last, sample.timeUs)
                    current.count++
                }
            }
        }
        return tracks.mapValues { (id, value) ->
            VideoTrackSummary(id, value.first, value.last, value.count)
        }
    }

    companion object {
        private const val MAX_HOLD_GAP_US = 750_000L
        private const val MAX_INTERPOLATION_GAP_US = 1_500_000L

        fun load(path: String): VideoAnalysisTimeline {
            var metadata: VideoAnalysisMetadata? = null
            val samples = File(path).useLines { lines ->
                lines.mapNotNull { raw ->
                    if (raw.isBlank()) return@mapNotNull null
                    val json = JSONObject(raw)
                    if (json.optString("kind") == "metadata") {
                        metadata = VideoAnalysisMetadata(
                            json.getInt("width"), json.getInt("height"),
                            json.getInt("rotation"), json.getLong("durationUs")
                        )
                        return@mapNotNull null
                    }
                    val time = json.optLong("time", Long.MIN_VALUE)
                    val array = json.optJSONArray("regions") ?: return@mapNotNull null
                    if (time == Long.MIN_VALUE) return@mapNotNull null
                    VideoFrameSample(time, (0 until array.length()).map { EditRegion.fromJson(array.getJSONObject(it)) })
                }.toList()
            }.distinctBy { it.timeUs }.sortedBy { it.timeUs }
            require(samples.isNotEmpty()) { "Video analysis timeline is empty" }
            return VideoAnalysisTimeline(samples, metadata)
        }

        fun fromSamples(samples: List<VideoFrameSample>): VideoAnalysisTimeline {
            require(samples.isNotEmpty())
            return VideoAnalysisTimeline(samples.distinctBy { it.timeUs }.sortedBy { it.timeUs })
        }

        private fun lerp(start: Float, end: Float, fraction: Float) = start + (end - start) * fraction
    }
}
