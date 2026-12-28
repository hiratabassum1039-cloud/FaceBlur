package com.example.faceblur.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import kotlin.math.max

class ImageMediaLoader(private val context: Context) {
    private val resolver get() = context.contentResolver

    data class ImageInfo(val width: Int, val height: Int, val orientation: Int)
    fun info(uri: Uri): ImageInfo {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Unsupported image" }
        val orientation = runCatching {
            resolver.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        val swap = orientation in 5..8
        return ImageInfo(if (swap) bounds.outHeight else bounds.outWidth,
            if (swap) bounds.outWidth else bounds.outHeight, orientation)
    }

    fun load(uri: Uri, maxDimension: Int? = 1600): Bitmap {
        val info = info(uri)
        if (maxDimension == null) {
            val pixels = info.width.toLong() * info.height
            val budget = Runtime.getRuntime().maxMemory() * 7 / 10
            require(pixels <= 24_000_000L && pixels * 24 <= budget) {
                "Image is too large to export safely on this device"
            }
        }
        var sample = 1
        if (maxDimension != null) while (max(info.width, info.height) / sample > maxDimension) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: error("Image could not be opened")
        val matrix = Matrix()
        when (info.orientation) {
            2 -> matrix.setScale(-1f, 1f)
            3 -> matrix.setRotate(180f)
            4 -> matrix.setScale(1f, -1f)
            5 -> { matrix.setScale(-1f, 1f); matrix.postRotate(270f) }
            6 -> matrix.setRotate(90f)
            7 -> { matrix.setScale(-1f, 1f); matrix.postRotate(90f) }
            8 -> matrix.setRotate(270f)
        }
        if (matrix.isIdentity) return bitmap
        val upright = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (upright !== bitmap) bitmap.recycle()
        return upright
    }
}
