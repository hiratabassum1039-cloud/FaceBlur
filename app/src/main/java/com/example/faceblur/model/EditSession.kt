package com.example.faceblur.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Coordinates are normalized against the upright source image or video frame. */
data class EditRegion(
    val id: String = UUID.randomUUID().toString(),
    val left: Float, val top: Float, val right: Float, val bottom: Float, val timeUs: Long = 0
) {
    fun toJson() = JSONObject().put("id", id).put("l", left.toDouble())
        .put("t", top.toDouble()).put("r", right.toDouble()).put("b", bottom.toDouble()).put("time", timeUs)
    companion object {
        fun fromJson(j: JSONObject) = EditRegion(j.getString("id"), j.getDouble("l").toFloat(),
            j.getDouble("t").toFloat(), j.getDouble("r").toFloat(), j.getDouble("b").toFloat(), j.optLong("time"))
    }
}

data class EditSession(
    val uri: String = "", val type: MediaType = MediaType.IMAGE, val action: String = "MEDIA",
    val width: Int = 0, val height: Int = 0, val rotation: Int = 0,
    val faces: List<EditRegion> = emptyList(), val selected: Set<String> = emptySet(),
    val manual: List<EditRegion> = emptyList(), val effect: String = "GAUSSIAN",
    val intensity: Int = 25, val color: Int = android.graphics.Color.BLACK,
    val shape: String = "OVAL", val format: String = "JPEG",
    val status: String = "", val resultUri: String = "", val analysisPath: String = "", val selectiveSafe: Boolean = true,
    val videoResolution: String = "1080p", val videoFrameRate: Int = 30,
    val videoShape: String = "AUTO", val videoFeather: Int = 40, val blurEntireVideo: Boolean = false
) {
    fun regions() = faces.filter { it.id in selected } + manual
    fun toJson(): String {
        fun array(regions: List<EditRegion>) = JSONArray().apply { regions.forEach { put(it.toJson()) } }
        return JSONObject().put("uri", uri).put("type", type.name).put("action", action)
            .put("width", width).put("height", height).put("rotation", rotation)
            .put("faces", array(faces)).put("selected", JSONArray(selected.toList()))
            .put("manual", array(manual)).put("effect", effect).put("intensity", intensity)
            .put("color", color).put("shape", shape).put("format", format)
            .put("status", status).put("result", resultUri).put("analysisPath", analysisPath)
            .put("selectiveSafe", selectiveSafe).put("videoResolution", videoResolution)
            .put("videoFrameRate", videoFrameRate).put("videoShape", videoShape)
            .put("videoFeather", videoFeather).put("blurEntireVideo", blurEntireVideo).toString()
    }
    companion object {
        fun fromJson(raw: String): EditSession {
            val j = JSONObject(raw)
            fun regions(key: String): List<EditRegion> {
                val a = j.optJSONArray(key) ?: return emptyList()
                return (0 until a.length()).map { EditRegion.fromJson(a.getJSONObject(it)) }
            }
            val selected = j.optJSONArray("selected") ?: JSONArray()
            return EditSession(j.optString("uri"), MediaType.valueOf(j.optString("type", "IMAGE")),
                j.optString("action", "MEDIA"), j.optInt("width"), j.optInt("height"), j.optInt("rotation"),
                regions("faces"), (0 until selected.length()).map { selected.getString(it) }.toSet(),
                regions("manual"), j.optString("effect", "GAUSSIAN"), j.optInt("intensity", 25),
                j.optInt("color", android.graphics.Color.BLACK), j.optString("shape", "OVAL"),
                j.optString("format", "JPEG"), j.optString("status"), j.optString("result"),
                j.optString("analysisPath"), j.optBoolean("selectiveSafe", true),
                j.optString("videoResolution", "1080p"), j.optInt("videoFrameRate", 30),
                j.optString("videoShape", "AUTO"), j.optInt("videoFeather", 40),
                j.optBoolean("blurEntireVideo", false))
        }
    }
}
