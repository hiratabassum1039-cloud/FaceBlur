package com.example.faceblur.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.example.faceblur.model.MediaType

object PreviewMedia {
    fun load(context: Context, uri: Uri, type: MediaType, timeUs: Long = 0, maxDimension: Int = 1600): Bitmap {
        if (type == MediaType.IMAGE) return ImageMediaLoader(context).load(uri, maxDimension)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val swap = rotation == 90 || rotation == 270
            val w = if (swap) height else width
            val h = if (swap) width else height
            val rawScale = if (width > 0 && height > 0) minOf(1f, maxDimension.toFloat() / maxOf(width, height)) else 1f
            val frame = if (Build.VERSION.SDK_INT >= 27 && width > 0 && height > 0) {
                retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST,
                    (width * rawScale).toInt().coerceAtLeast(1), (height * rawScale).toInt().coerceAtLeast(1))
            } else retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
            val decoded = frame ?: error("Video frame unavailable")
            val scale = minOf(1f, maxDimension.toFloat() / maxOf(decoded.width, decoded.height))
            val small = if (scale < 1f) Bitmap.createScaledBitmap(decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1), true) else decoded
            val upright = VideoFrames.orientFrame(small, rotation, w, h)
            if (small !== decoded) decoded.recycle()
            if (upright !== small) small.recycle()
            return upright
        } finally { retriever.release() }
    }
}
