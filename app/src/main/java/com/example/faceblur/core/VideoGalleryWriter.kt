package com.example.faceblur.core

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.util.UUID

object VideoGalleryWriter {
    fun save(context: Context, file: File): Uri {
        require(file.isFile && file.length()>0)
        if (Build.VERSION.SDK_INT < 29) return MediaExportHelper().saveVideoToGallery(context,file)
            ?: error("Gallery save failed")
        val resolver=context.contentResolver
        val values=ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME,"FaceBlur_" + UUID.randomUUID() + ".mp4")
            put(MediaStore.Video.Media.MIME_TYPE,"video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH,Environment.DIRECTORY_MOVIES + "/FaceBlur")
            put(MediaStore.Video.Media.IS_PENDING,1)
        }
        val uri=resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,values) ?: error("Gallery unavailable")
        try {
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                ?: error("Could not open gallery output")
            values.clear(); values.put(MediaStore.Video.Media.IS_PENDING,0)
            check(resolver.update(uri,values,null,null)>0) { "Could not publish video" }
            return uri
        } catch (e: Exception) { runCatching { resolver.delete(uri,null,null) }; throw e }
    }
}