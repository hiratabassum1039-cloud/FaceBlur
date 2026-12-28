package com.example.faceblur.core

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.faceblur.model.EditRegion
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException

data class VideoAnalysis(val width: Int, val height: Int, val rotation: Int,
    val faces: List<EditRegion>, val path: String, val selectiveSafe: Boolean)

class VideoFaceAnalyzer(private val context: Context) {
    suspend fun analyze(uri: Uri, progress: (Int, Int, Int) -> Unit): VideoAnalysis {
        val info=VideoFrames.info(context,uri)
        val dir=File(context.filesDir,"video-analysis").apply { mkdirs() }
        val file=File(dir,UUID.randomUUID().toString()+".jsonl")
        val association=FaceTrackAssociator()
        var successfulDetections=0
        var detectionFailures=0
        var lastDetectionError: Exception?=null
        try {
            FaceDetectorHelper(minFaceSize=0.04f, enableTracking=true).use { detector ->
                file.bufferedWriter().use { out ->
                    out.write(JSONObject().put("kind", "metadata").put("width", info.width)
                        .put("height", info.height).put("rotation", info.rotation)
                        .put("durationUs", info.durationUs).toString())
                    out.newLine()
                    VideoFrames.decodeSamples(context,uri,info) { time, bitmap, done, total ->
                        val observations = try {
                            detector.detectObservations(bitmap).also { successfulDetections++ }
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            detectionFailures++
                            lastDetectionError=e
                            Log.w(TAG, "Face detection failed at video timestamp ${time}us", e)
                            emptyList()
                        }
                        val boxes=mutableListOf<EditRegion>()
                        val trackingIds=mutableListOf<Int?>()
                        observations.forEach { observation ->
                            val b=observation.bounds
                            val l=(b.left/bitmap.width).coerceIn(0f,1f); val t=(b.top/bitmap.height).coerceIn(0f,1f)
                            val r=(b.right/bitmap.width).coerceIn(0f,1f); val d=(b.bottom/bitmap.height).coerceIn(0f,1f)
                            if (r>l && d>t) {
                                boxes += EditRegion(left=l,top=t,right=r,bottom=d,timeUs=time)
                                trackingIds += observation.trackingId
                            }
                        }
                        val regions=association.addFrame(time,boxes,trackingIds)
                        val array=JSONArray(); regions.forEach { array.put(it.toJson()) }
                        out.write(JSONObject().put("time",time).put("regions",array).toString()); out.newLine()
                        progress(done,total,association.faces().size)
                    }
                }
            }
            if (successfulDetections == 0 && detectionFailures > 0) {
                throw IllegalStateException("Face detection failed on every sampled video frame", lastDetectionError)
            }
            return VideoAnalysis(info.width,info.height,info.rotation,association.faces(),file.absolutePath,association.selectiveSafe)
        } catch (e: Exception) { file.delete(); throw e }
    }

    private companion object { const val TAG = "VideoFaceAnalyzer" }
}
