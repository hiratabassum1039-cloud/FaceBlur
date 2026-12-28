package com.example.faceblur.model

import org.json.JSONObject
import java.util.UUID

enum class MediaType {
    IMAGE,
    VIDEO
}

/**
 * Model representing a processed media item saved in the recent edits list.
 */
data class RecentEditItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val mediaType: MediaType,
    val filePath: String,
    val timestamp: Long = System.currentTimeMillis(),
    val thumbnailPath: String? = null,
    val fileSize: Long = 0L,
    val faceCount: Int = 0,
    val blurType: String = "GAUSSIAN"
) {
    fun toJsonObject(): JSONObject {
        return JSONObject().apply {
            put("id", id)
            put("title", title)
            put("mediaType", mediaType.name)
            put("filePath", filePath)
            put("timestamp", timestamp)
            put("thumbnailPath", thumbnailPath ?: JSONObject.NULL)
            put("fileSize", fileSize)
            put("faceCount", faceCount)
            put("blurType", blurType)
        }
    }

    companion object {
        fun fromJsonObject(json: JSONObject): RecentEditItem {
            val mediaTypeStr = json.optString("mediaType", MediaType.IMAGE.name)
            val mediaType = try {
                MediaType.valueOf(mediaTypeStr.uppercase())
            } catch (_: Exception) {
                MediaType.IMAGE
            }
            val thumb = if (json.isNull("thumbnailPath")) null else json.optString("thumbnailPath")
            return RecentEditItem(
                id = json.optString("id", UUID.randomUUID().toString()),
                title = json.optString("title", "Untitled"),
                mediaType = mediaType,
                filePath = json.optString("filePath", ""),
                timestamp = json.optLong("timestamp", System.currentTimeMillis()),
                thumbnailPath = if (thumb.isNullOrBlank()) null else thumb,
                fileSize = json.optLong("fileSize", 0L),
                faceCount = json.optInt("faceCount", 0),
                blurType = json.optString("blurType", "GAUSSIAN")
            )
        }
    }
}
