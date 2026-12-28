package com.example.faceblur.core

import com.example.faceblur.model.EditRegion
import kotlin.math.abs
import kotlin.math.hypot

/** Conservative spatial association. Ambiguous or interrupted tracks cannot be selectively exported. */
class FaceTrackAssociator {
    private data class Track(
        val id: String,
        var last: EditRegion,
        var time: Long,
        var frame: Int,
        var mlKitId: Int?
    )
    private val tracks = mutableListOf<Track>()
    private val representatives = mutableListOf<EditRegion>()
    private var frame = 0
    private var previousTime = Long.MIN_VALUE
    var selectiveSafe = true
        private set
    fun faces(): List<EditRegion> = representatives.toList()

    fun addFrame(time: Long, boxes: List<EditRegion>): List<EditRegion> = addFrame(time, boxes, emptyList())

    fun addFrame(time: Long, boxes: List<EditRegion>, trackingIds: List<Int?>): List<EditRegion> {
        require(time >= previousTime) { "Video timestamps are not ordered" }
        require(trackingIds.isEmpty() || trackingIds.size == boxes.size) { "Tracking IDs do not match face boxes" }
        previousTime = time
        val candidates = mutableListOf<Triple<Int, Int, Float>>()
        fun distance(a: EditRegion, b: EditRegion): Float {
            val dx = (a.left + a.right - b.left - b.right) / 2
            val dy = (a.top + a.bottom - b.top - b.bottom) / 2
            return hypot(dx, dy) + abs((a.right-a.left)-(b.right-b.left))*0.4f
        }
        fun intersectionOverUnion(a: EditRegion, b: EditRegion): Float {
            val width = (minOf(a.right, b.right) - maxOf(a.left, b.left)).coerceAtLeast(0f)
            val height = (minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)).coerceAtLeast(0f)
            val intersection = width * height
            val union = (a.right - a.left) * (a.bottom - a.top) +
                (b.right - b.left) * (b.bottom - b.top) - intersection
            return if (union > 0f) intersection / union else 0f
        }
        for (i in boxes.indices) for (j in tracks.indices) {
            val track = tracks[j]
            if (time - track.time in 0..MAX_ASSOCIATION_GAP_US) {
                val observationId = trackingIds.getOrNull(i)
                val sameMlKitTrack = observationId != null && track.mlKitId == observationId
                val d = distance(boxes[i], track.last)
                val iou = intersectionOverUnion(boxes[i], track.last)
                if (sameMlKitTrack) candidates.add(Triple(i, j, -1f))
                else if ((observationId == null || track.mlKitId == null) &&
                    (iou >= MIN_IOU || d < MAX_CENTER_DISTANCE)) {
                    candidates.add(Triple(i, j, 1f - iou + d * 0.25f))
                }
            }
        }
        for (i in boxes.indices) {
            val options = candidates.filter { it.first == i }.sortedBy { it.third }
            if (options.size > 1 && options[0].third >= 0f && options[1].third-options[0].third < 0.06f) selectiveSafe = false
        }
        for (j in tracks.indices) {
            val options = candidates.filter { it.second == j }.sortedBy { it.third }
            if (options.size > 1 && options[0].third >= 0f && options[1].third-options[0].third < 0.06f) selectiveSafe = false
        }
        val assigned = mutableMapOf<Int, Int>()
        val used = mutableSetOf<Int>()
        for ((i, j, _) in candidates.sortedBy { it.third }) {
            if (i !in assigned && used.add(j)) assigned[i] = j
        }
        val regions = boxes.mapIndexed { i, box ->
            val j = assigned[i]
            if (j != null) {
                val track = tracks[j]
                if (time-track.time > MAX_SAFE_TRACK_GAP_US) selectiveSafe = false
                val region = box.copy(id = track.id)
                if (track.mlKitId == null) track.mlKitId = trackingIds.getOrNull(i)
                track.last = region; track.time = time; track.frame = frame
                region
            } else {
                if (frame > 0 && trackingIds.getOrNull(i) == null) selectiveSafe = false
                require(representatives.size < 200) { "Too many face tracks. Try a shorter video." }
                tracks.add(Track(box.id, box, time, frame, trackingIds.getOrNull(i)))
                representatives.add(box)
                box
            }
        }
        frame++
        return regions
    }

    companion object {
        private const val MAX_ASSOCIATION_GAP_US = 2_000_000L
        private const val MAX_SAFE_TRACK_GAP_US = 1_500_000L
        private const val MAX_CENTER_DISTANCE = 0.16f
        private const val MIN_IOU = 0.05f
    }
}
