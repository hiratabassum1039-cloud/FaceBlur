package com.example.faceblur.core

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.faceblur.model.MediaType
import com.example.faceblur.model.RecentEditItem
import java.io.File
import java.io.FileOutputStream

/**
 * Helper utility to save processed Bitmaps and Videos to public Android MediaStore gallery
 * and register them in [RecentEditsRepository].
 */
class MediaExportHelper {

    /**
     * Saves a processed [Bitmap] to the public Android MediaStore gallery (Pictures/FaceBlur).
     */
    fun saveImageToGallery(
        context: Context,
        bitmap: Bitmap,
        title: String? = null
    ): Uri? {
        val fileName = title?.takeIf { it.isNotBlank() } ?: "FaceBlur_${System.currentTimeMillis()}"
        val resolver = context.contentResolver

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, "$fileName.jpg")
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/FaceBlur")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }

                val imageUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                if (imageUri != null) {
                    resolver.openOutputStream(imageUri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                    }
                    contentValues.clear()
                    contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(imageUri, contentValues, null, null)
                }
                imageUri
            } else {
                val imagesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                val faceBlurDir = File(imagesDir, "FaceBlur").apply { if (!exists()) mkdirs() }
                val imageFile = File(faceBlurDir, "$fileName.jpg")

                FileOutputStream(imageFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
                }

                val contentValues = ContentValues().apply {
                    @Suppress("DEPRECATION")
                    put(MediaStore.Images.Media.DATA, imageFile.absolutePath)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                }
                resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Saves a processed video [File] to the public Android MediaStore gallery (Movies/FaceBlur).
     */
    fun saveVideoToGallery(
        context: Context,
        videoFile: File,
        title: String? = null
    ): Uri? {
        if (!videoFile.exists() || videoFile.length() <= 0) return null

        val fileName = title?.takeIf { it.isNotBlank() } ?: "FaceBlur_${System.currentTimeMillis()}"
        val resolver = context.contentResolver

        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, "$fileName.mp4")
                    put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/FaceBlur")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }

                val videoUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, contentValues)
                if (videoUri != null) {
                    resolver.openOutputStream(videoUri)?.use { out ->
                        videoFile.inputStream().use { input ->
                            input.copyTo(out)
                        }
                    }
                    contentValues.clear()
                    contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(videoUri, contentValues, null, null)
                }
                videoUri
            } else {
                val moviesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                val faceBlurDir = File(moviesDir, "FaceBlur").apply { if (!exists()) mkdirs() }
                val destFile = File(faceBlurDir, "$fileName.mp4")

                videoFile.copyTo(destFile, overwrite = true)

                val contentValues = ContentValues().apply {
                    @Suppress("DEPRECATION")
                    put(MediaStore.Video.Media.DATA, destFile.absolutePath)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                }
                resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, contentValues)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Saves a processed [Bitmap] to the MediaStore gallery and registers it in [RecentEditsRepository].
     */
    fun registerSavedVideo(context: Context, file: File, uri: Uri, title: String,
        faceCount: Int, blurType: String): RecentEditItem {
        val item = RecentEditItem(title = title, mediaType = MediaType.VIDEO, filePath = uri.toString(),
            thumbnailPath = extractVideoThumbnail(context, file, title), fileSize = file.length(),
            faceCount = faceCount, blurType = blurType)
        RecentEditsRepository(context).addRecentEdit(item)
        return item
    }

    fun registerSavedImage(context: Context, bitmap: Bitmap, uri: Uri, title: String,
        faceCount: Int, blurType: String): RecentEditItem {
        val bytes = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
        }.getOrNull() ?: 0L
        val item = RecentEditItem(title = title, mediaType = MediaType.IMAGE, filePath = uri.toString(),
            thumbnailPath = saveBitmapThumbnail(context, bitmap, title), fileSize = bytes.coerceAtLeast(0),
            faceCount = faceCount, blurType = blurType)
        RecentEditsRepository(context).addRecentEdit(item)
        return item
    }

    fun saveAndRegisterImage(
        context: Context,
        bitmap: Bitmap,
        title: String? = null,
        faceCount: Int = 0,
        blurType: String = "GAUSSIAN"
    ): RecentEditItem? {
        val itemTitle = title?.takeIf { it.isNotBlank() } ?: "FaceBlur_${System.currentTimeMillis()}"
        val savedUri = saveImageToGallery(context, bitmap, itemTitle) ?: return null

        val thumbPath = saveBitmapThumbnail(context, bitmap, itemTitle)

        val recentItem = RecentEditItem(
            title = itemTitle,
            mediaType = MediaType.IMAGE,
            filePath = savedUri.toString(),
            timestamp = System.currentTimeMillis(),
            thumbnailPath = thumbPath,
            fileSize = bitmap.allocationByteCount.toLong(),
            faceCount = faceCount,
            blurType = blurType
        )

        RecentEditsRepository(context).addRecentEdit(recentItem)
        return recentItem
    }

    /**
     * Saves a processed video [File] to the MediaStore gallery and registers it in [RecentEditsRepository].
     */
    fun saveAndRegisterVideo(
        context: Context,
        videoFile: File,
        title: String? = null,
        faceCount: Int = 0,
        blurType: String = "GAUSSIAN"
    ): RecentEditItem? {
        val itemTitle = title?.takeIf { it.isNotBlank() } ?: "FaceBlur_${System.currentTimeMillis()}"
        val savedUri = saveVideoToGallery(context, videoFile, itemTitle) ?: return null

        val thumbPath = extractVideoThumbnail(context, videoFile, itemTitle)

        val recentItem = RecentEditItem(
            title = itemTitle,
            mediaType = MediaType.VIDEO,
            filePath = savedUri.toString(),
            timestamp = System.currentTimeMillis(),
            thumbnailPath = thumbPath,
            fileSize = videoFile.length(),
            faceCount = faceCount,
            blurType = blurType
        )

        RecentEditsRepository(context).addRecentEdit(recentItem)
        return recentItem
    }

    private fun saveBitmapThumbnail(context: Context, bitmap: Bitmap, title: String): String? {
        return try {
            val maxDim = 300
            val scale = minOf(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height, 1.0f)
            val thumbW = (bitmap.width * scale).toInt().coerceAtLeast(1)
            val thumbH = (bitmap.height * scale).toInt().coerceAtLeast(1)

            val scaledThumb = Bitmap.createScaledBitmap(bitmap, thumbW, thumbH, true)
            val thumbsDir = File(context.cacheDir, "thumbnails").apply { if (!exists()) mkdirs() }
            val thumbFile = File(thumbsDir, "thumb_$title.jpg")

            FileOutputStream(thumbFile).use { out ->
                scaledThumb.compress(Bitmap.CompressFormat.JPEG, 80, out)
            }
            if (scaledThumb != bitmap && !scaledThumb.isRecycled) {
                scaledThumb.recycle()
            }
            thumbFile.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun extractVideoThumbnail(context: Context, videoFile: File, title: String): String? {
        return try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(videoFile.absolutePath)
            val frame = retriever.frameAtTime
            retriever.release()

            if (frame != null) {
                saveBitmapThumbnail(context, frame, title)
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
