package com.example.faceblur.core

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.util.UUID

object ImageGalleryWriter {
    fun save(context: Context, bitmap: Bitmap, format: String, original: Boolean = false): Uri {
        val png = format == "PNG"
        val ext = if (png) "png" else "jpg"
        val mime = if (png) "image/png" else "image/jpeg"
        val name = (if (original) "FaceBlur_Original_" else "FaceBlur_") + UUID.randomUUID() + "." + ext
        val compression = if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val quality = if (format == "JPEG_HIGH") 100 else if (AppPreferences(context).quality == "High") 95 else 80
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/FaceBlur")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Gallery could not create a file")
            try {
                resolver.openOutputStream(uri)?.use { check(bitmap.compress(compression, quality, it)) }
                    ?: error("Gallery could not open the file")
                values.clear(); values.put(MediaStore.Images.Media.IS_PENDING, 0)
                check(resolver.update(uri, values, null, null) > 0) { "Gallery could not publish the file" }
                return uri
            } catch (e: Exception) { runCatching { resolver.delete(uri, null, null) }; throw e }
        }
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "FaceBlur")
        check(dir.exists() || dir.mkdirs()) { "Storage unavailable" }
        val file = File(dir, name)
        try {
            file.outputStream().use { check(bitmap.compress(compression, quality, it)) }
            val values = ContentValues().apply {
                @Suppress("DEPRECATION")
                put(MediaStore.Images.Media.DATA, file.absolutePath)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
            }
            return resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Gallery registration failed")
        } catch (e: Exception) { file.delete(); throw e }
    }
}