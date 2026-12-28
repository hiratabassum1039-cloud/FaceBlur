package com.example.faceblur.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.roundToInt

data class VideoInfo(val width: Int, val height: Int, val rotation: Int, val durationUs: Long, val frames: Int)

object VideoFrames {
    private fun format(extractor: MediaExtractor): MediaFormat {
        for (i in 0 until extractor.trackCount) {
            val f=extractor.getTrackFormat(i)
            if (f.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true) {
                extractor.selectTrack(i); return f
            }
        }
        error("No video track")
    }
    fun info(context: Context, uri: Uri): VideoInfo {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            if (rawWidth > 0 && rawHeight > 0) {
                val rotation = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0).floorRotation()
                val durationUs = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L)
                    .coerceAtLeast(0L) * 1_000L
                val frames = runCatching {
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toIntOrNull() ?: 0
                }.getOrDefault(0).coerceAtLeast(0)
                val swap = rotation == 90 || rotation == 270
                return VideoInfo(if (swap) rawHeight else rawWidth, if (swap) rawWidth else rawHeight,
                    rotation, durationUs, frames)
            }
        } catch (_: Exception) {
            // Fall back to the extractor metadata below. The analyzer reports a real failure
            // only when neither Android media API can inspect the selected URI.
        } finally {
            runCatching { retriever.release() }
        }

        val ex=MediaExtractor()
        try {
            ex.setDataSource(context,uri,null)
            val f=format(ex)
            val rotation=if (f.containsKey(MediaFormat.KEY_ROTATION)) f.getInteger(MediaFormat.KEY_ROTATION).floorRotation() else 0
            val w=f.getInteger(MediaFormat.KEY_WIDTH); val h=f.getInteger(MediaFormat.KEY_HEIGHT)
            val swap=rotation == 90 || rotation == 270
            return VideoInfo(if (swap) h else w, if (swap) w else h, rotation,
                if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) else 0,
                runCatching { f.getInteger("frame-count") }.getOrDefault(0))
        } finally { ex.release() }
    }

    /** Decode a bounded set of real source-video frames for face analysis. */
    suspend fun decodeSamples(
        context: Context,
        uri: Uri,
        info: VideoInfo,
        maxSamples: Int = 120,
        maxDimension: Int = 960,
        frame: suspend (Long, Bitmap, Int, Int) -> Unit
    ): Int {
        require(maxSamples > 0 && maxDimension > 0)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val durationUs = info.durationUs.coerceAtLeast(0L)
            val sampleCount = if (durationUs == 0L) 1 else
                ((durationUs + SAMPLE_INTERVAL_US - 1L) / SAMPLE_INTERVAL_US).toInt().coerceIn(1, maxSamples)
            val rawWidth = if (info.rotation == 90 || info.rotation == 270) info.height else info.width
            val rawHeight = if (info.rotation == 90 || info.rotation == 270) info.width else info.height
            val scale = minOf(1f, maxDimension.toFloat() / maxOf(rawWidth, rawHeight).coerceAtLeast(1))
            val targetWidth = (rawWidth * scale).roundToEvenPositive()
            val targetHeight = (rawHeight * scale).roundToEvenPositive()
            for (index in 0 until sampleCount) {
                currentCoroutineContext().ensureActive()
                val timeUs = when {
                    sampleCount == 1 -> 0L
                    durationUs <= 1L -> 0L
                    else -> index.toLong() * (durationUs - 1L) / (sampleCount - 1)
                }
                val source = if (Build.VERSION.SDK_INT >= 27) {
                    runCatching {
                        retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST,
                            targetWidth, targetHeight)
                    }.getOrNull() ?: runCatching {
                        retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                    }.getOrNull()
                } else runCatching {
                    retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                }.getOrNull()
                val raw = source ?: error("No video frame decoded near ${timeUs}us")
                val scaled = if (Build.VERSION.SDK_INT < 27 && maxOf(raw.width, raw.height) > maxDimension) {
                    val factor = maxDimension.toFloat() / maxOf(raw.width, raw.height)
                    Bitmap.createScaledBitmap(raw, (raw.width * factor).roundToEvenPositive(),
                        (raw.height * factor).roundToEvenPositive(), true).also { if (it !== raw) raw.recycle() }
                } else raw
                val upright = orientFrame(scaled, info.rotation, info.width, info.height)
                try {
                    check(upright.width > 0 && upright.height > 0) { "Decoded video frame has invalid dimensions" }
                    frame(timeUs, upright, index + 1, sampleCount)
                } finally {
                    if (upright !== scaled) upright.recycle()
                    scaled.recycle()
                }
            }
            return sampleCount
        } finally {
            retriever.release()
        }
    }

    fun rotateFrame(bitmap: Bitmap, rotation: Int): Bitmap {
        val degrees = rotation.floorRotation()
        if (degrees == 0) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height,
            Matrix().apply { postRotate(degrees.toFloat()) }, true)
    }

    fun orientFrame(bitmap: Bitmap, rotation: Int, displayWidth: Int, displayHeight: Int): Bitmap {
        val degrees = rotation.floorRotation()
        if (degrees == 0) return bitmap
        if (degrees == 90 || degrees == 270) {
            val actualAspect = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)
            val displayAspect = displayWidth.toFloat() / displayHeight.coerceAtLeast(1)
            if (kotlin.math.abs(actualAspect - displayAspect) < 0.02f) return bitmap
        }
        return rotateFrame(bitmap, degrees)
    }
    /**
     * Decodes every source presentation timestamp through Android's retriever. Some hardware
     * MediaCodec decoders throw CodecException from dequeueInputBuffer for otherwise readable
     * high-resolution clips; the retriever is the same path that successfully produced the
     * analysis frames and keeps a single bitmap alive at a time.
     *
     * The callback owns the bitmap only for the duration of the call.
     */
    suspend fun decode(
        context: Context,
        uri: Uri,
        outputWidth: Int? = null,
        outputHeight: Int? = null,
        outputFrameRate: Int = 30,
        frame: suspend (Long, Bitmap) -> Unit
    ) {
        val extractor = MediaExtractor()
        val retriever = MediaMetadataRetriever()
        try {
            extractor.setDataSource(context, uri, null)
            val sourceFormat = format(extractor)
            val rotation = if (sourceFormat.containsKey(MediaFormat.KEY_ROTATION))
                sourceFormat.getInteger(MediaFormat.KEY_ROTATION).floorRotation() else 0
            val sourceWidth = sourceFormat.getInteger(MediaFormat.KEY_WIDTH)
            val sourceHeight = sourceFormat.getInteger(MediaFormat.KEY_HEIGHT)
            val swap = rotation == 90 || rotation == 270
            val sourceDisplayWidth = if (swap) sourceHeight else sourceWidth
            val sourceDisplayHeight = if (swap) sourceWidth else sourceHeight
            val displayWidth = outputWidth?.coerceAtLeast(2) ?: sourceDisplayWidth
            val displayHeight = outputHeight?.coerceAtLeast(2) ?: sourceDisplayHeight
            val rawTargetWidth = if (swap) displayHeight else displayWidth
            val rawTargetHeight = if (swap) displayWidth else displayHeight
            val durationUs = if (sourceFormat.containsKey(MediaFormat.KEY_DURATION))
                sourceFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(0L) else 0L
            val fps = outputFrameRate.coerceIn(1, 60)
            retriever.setDataSource(context, uri)

            val frameCount = if (durationUs > 0L)
                ((durationUs * fps + 999_999L) / 1_000_000L).toInt().coerceAtLeast(1) else 1
            for (index in 0 until frameCount) {
                currentCoroutineContext().ensureActive()
                val timeUs = if (durationUs > 0L) index.toLong() * 1_000_000L / fps else 0L
                val decoded = (if (Build.VERSION.SDK_INT >= 27) {
                    runCatching {
                        retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST,
                            rawTargetWidth, rawTargetHeight)
                    }.getOrNull() ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                } else retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST))
                    ?: error("Could not decode video frame at ${timeUs}us")
                val upright = orientFrame(decoded, rotation, displayWidth, displayHeight)
                val output = if (upright.width == displayWidth && upright.height == displayHeight) upright else {
                    val aspectError = kotlin.math.abs(
                        upright.width.toFloat() / upright.height.coerceAtLeast(1) -
                            displayWidth.toFloat() / displayHeight.coerceAtLeast(1)
                    )
                    check(aspectError < 0.02f) { "Decoded frame dimensions do not match the source video" }
                    Bitmap.createScaledBitmap(upright, displayWidth, displayHeight, true)
                }
                try {
                    check(output.width > 0 && output.height > 0) { "Decoded video frame has invalid dimensions" }
                    frame(timeUs, output)
                } finally {
                    if (output !== upright) output.recycle()
                    if (upright !== decoded) upright.recycle()
                    decoded.recycle()
                }
            }
        } finally {
            runCatching { retriever.release() }
            extractor.release()
        }
    }
    private fun Int.floorRotation() = ((this % 360) + 360) % 360
    private fun Float.roundToEvenPositive() = roundToInt().coerceAtLeast(2).let { if (it % 2 == 0) it else it - 1 }

    private const val SAMPLE_INTERVAL_US = 500_000L
}
