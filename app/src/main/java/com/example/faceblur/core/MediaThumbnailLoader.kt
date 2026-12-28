package com.example.faceblur.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import android.widget.ImageView
import com.example.faceblur.R
import com.example.faceblur.model.MediaType
import com.example.faceblur.model.RecentEditItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

object MediaThumbnailLoader {
    fun bind(view: ImageView, item: RecentEditItem): Job {
        view.setImageResource(R.drawable.ic_blur_faces)
        val context = view.context.applicationContext
        return CoroutineScope(Dispatchers.Main.immediate).launch {
            val bitmap = withContext(Dispatchers.IO) {
                runCatching { load(context, item) }.getOrNull()
            }
            if (bitmap != null) view.setImageBitmap(bitmap)
        }
    }
    private fun load(context: Context, item: RecentEditItem): Bitmap? {
        item.thumbnailPath?.let { path ->
            if (File(path).isFile) BitmapFactory.decodeFile(path)?.let { return it }
        }
        val parsed = Uri.parse(item.filePath)
        val uri = if (parsed.scheme == null) Uri.fromFile(File(item.filePath)) else parsed
        if (Build.VERSION.SDK_INT >= 29 && uri.scheme == "content") {
            runCatching { context.contentResolver.loadThumbnail(uri, Size(300, 300), null) }
                .getOrNull()?.let { return it }
        }
        if (item.mediaType == MediaType.IMAGE) return ImageMediaLoader(context).load(uri, 300)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            return if (Build.VERSION.SDK_INT >= 27)
                retriever.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 300, 300)
            else retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { frame ->
                val scale = minOf(300f / frame.width, 300f / frame.height, 1f)
                val small = Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt().coerceAtLeast(1),
                    (frame.height * scale).toInt().coerceAtLeast(1), true)
                if (small !== frame) frame.recycle()
                small
            }
        } finally { retriever.release() }
    }
}