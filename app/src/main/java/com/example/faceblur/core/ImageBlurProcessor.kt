package com.example.faceblur.core

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/**
 * Blur style options supported by [ImageBlurProcessor].
 */
enum class BlurType {
    GAUSSIAN,
    MOSAIC,
    COLOR_TINT,
    BACKGROUND_BLUR
}

/**
 * Mask shape for face blur region.
 */
enum class MaskShape {
    OVAL,
    RECTANGLE
}

/**
 * Configuration options for image blur processing.
 */
data class BlurOptions(
    val blurType: BlurType = BlurType.GAUSSIAN,
    val radius: Float = 25f,
    val pixelSize: Int = 20,
    val tintColor: Int = Color.BLACK,
    val shape: MaskShape = MaskShape.OVAL,
    val featherPercent: Int = 0
)

/**
 * Core image processing engine for applying Gaussian, Mosaic, Color Tint, and Background blur
 * to Bitmaps given detected face bounds.
 */
class ImageBlurProcessor {

    /**
     * Main entry point to process a [sourceBitmap] with given [faceRects] and [options].
     */
    fun processImage(
        sourceBitmap: Bitmap,
        faceRects: List<RectF>,
        options: BlurOptions = BlurOptions()
    ): Bitmap {
        if (sourceBitmap.isRecycled || sourceBitmap.width <= 0 || sourceBitmap.height <= 0) {
            return sourceBitmap
        }

        if (options.blurType == BlurType.BACKGROUND_BLUR) {
            return applyBackgroundBlur(sourceBitmap, faceRects, options)
        }

        val resultBitmap = sourceBitmap.copy(Bitmap.Config.ARGB_8888, true)

        if (faceRects.isEmpty()) {
            return resultBitmap
        }

        val canvas = Canvas(resultBitmap)

        for (rect in faceRects) {
            val validRect = clampRect(rect, sourceBitmap.width, sourceBitmap.height)
            if (validRect.width() <= 1f || validRect.height() <= 1f) continue

            val facePath = Path().apply {
                if (options.shape == MaskShape.OVAL) {
                    addOval(validRect, Path.Direction.CW)
                } else {
                    addRect(validRect, Path.Direction.CW)
                }
            }

            when (options.blurType) {
                BlurType.GAUSSIAN -> {
                    val croppedFace = cropRegion(sourceBitmap, validRect) ?: continue
                    val blurredFace = gaussianBlur(croppedFace, options.radius)
                    drawMaskedBitmap(canvas, blurredFace, validRect, facePath, options.featherPercent)
                    if (croppedFace != sourceBitmap && !croppedFace.isRecycled) croppedFace.recycle()
                    if (blurredFace != croppedFace && !blurredFace.isRecycled) blurredFace.recycle()
                }

                BlurType.MOSAIC -> {
                    val croppedFace = cropRegion(sourceBitmap, validRect) ?: continue
                    val pixelatedFace = mosaicBlur(croppedFace, options.pixelSize)
                    drawMaskedBitmap(canvas, pixelatedFace, validRect, facePath, options.featherPercent)
                    if (croppedFace != sourceBitmap && !croppedFace.isRecycled) croppedFace.recycle()
                    if (pixelatedFace != croppedFace && !pixelatedFace.isRecycled) pixelatedFace.recycle()
                }

                BlurType.COLOR_TINT -> {
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = options.tintColor
                        style = Paint.Style.FILL
                        val radius = minOf(validRect.width(), validRect.height()) *
                            options.featherPercent.coerceIn(0, 100) / 100f * 0.12f
                        if (radius > 0f) maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
                    }
                    canvas.save()
                    canvas.clipRect(validRect)
                    canvas.drawPath(facePath, paint)
                    canvas.restore()
                }

                BlurType.BACKGROUND_BLUR -> {
                    // Handled above
                }
            }
        }

        return resultBitmap
    }

    /**
     * Applies Gaussian blur to face regions in a bitmap.
     */
    fun applyGaussianBlur(
        sourceBitmap: Bitmap,
        faceRects: List<RectF>,
        radius: Float = 25f,
        shape: MaskShape = MaskShape.OVAL
    ): Bitmap {
        return processImage(sourceBitmap, faceRects, BlurOptions(BlurType.GAUSSIAN, radius = radius, shape = shape))
    }

    /**
     * Applies Mosaic/Pixelation blur to face regions in a bitmap.
     */
    fun applyMosaicBlur(
        sourceBitmap: Bitmap,
        faceRects: List<RectF>,
        pixelSize: Int = 20,
        shape: MaskShape = MaskShape.OVAL
    ): Bitmap {
        return processImage(sourceBitmap, faceRects, BlurOptions(BlurType.MOSAIC, pixelSize = pixelSize, shape = shape))
    }

    /**
     * Applies Color Tint mask/blur to face regions in a bitmap.
     */
    fun applyColorTintBlur(
        sourceBitmap: Bitmap,
        faceRects: List<RectF>,
        tintColor: Int = Color.BLACK,
        shape: MaskShape = MaskShape.OVAL
    ): Bitmap {
        return processImage(sourceBitmap, faceRects, BlurOptions(BlurType.COLOR_TINT, tintColor = tintColor, shape = shape))
    }

    /**
     * Blurs everything in the image except the specified face regions.
     */
    fun applyBackgroundBlur(
        sourceBitmap: Bitmap,
        faceRects: List<RectF>,
        options: BlurOptions = BlurOptions(BlurType.BACKGROUND_BLUR, radius = 25f)
    ): Bitmap {
        val blurredFull = gaussianBlur(sourceBitmap, options.radius)
        if (faceRects.isEmpty()) {
            return blurredFull
        }

        val resultBitmap = blurredFull.copy(Bitmap.Config.ARGB_8888, true)
        if (blurredFull != sourceBitmap && !blurredFull.isRecycled) {
            blurredFull.recycle()
        }

        val canvas = Canvas(resultBitmap)

        for (rect in faceRects) {
            val validRect = clampRect(rect, sourceBitmap.width, sourceBitmap.height)
            if (validRect.width() <= 1f || validRect.height() <= 1f) continue

            val facePath = Path().apply {
                if (options.shape == MaskShape.OVAL) {
                    addOval(validRect, Path.Direction.CW)
                } else {
                    addRect(validRect, Path.Direction.CW)
                }
            }

            val sharpCrop = cropRegion(sourceBitmap, validRect) ?: continue
            drawMaskedBitmap(canvas, sharpCrop, validRect, facePath, options.featherPercent)
            if (sharpCrop != sourceBitmap && !sharpCrop.isRecycled) {
                sharpCrop.recycle()
            }
        }

        return resultBitmap
    }

    /**
     * Perform fast downscaled Gaussian/Box blur on a [Bitmap].
     */
    fun gaussianBlur(src: Bitmap, radius: Float): Bitmap {
        val r = radius.coerceIn(1f, 100f)
        val scale = (1f / (r * 0.35f)).coerceIn(0.05f, 0.5f)
        val scaledW = (src.width * scale).toInt().coerceAtLeast(1)
        val scaledH = (src.height * scale).toInt().coerceAtLeast(1)

        val scaled = Bitmap.createScaledBitmap(src, scaledW, scaledH, true)
        // Repeated separable box filters approximate a Gaussian kernel.
        val boxRadius = (r * scale / kotlin.math.sqrt(3f)).toInt().coerceAtLeast(1)
        var filtered = scaled
        repeat(3) {
            val next = boxBlur(filtered, boxRadius)
            if (filtered !== src) filtered.recycle()
            filtered = next
        }
        val result = Bitmap.createScaledBitmap(filtered, src.width, src.height, true)
        if (filtered !== result && filtered !== src) filtered.recycle()
        return result
    }

    /**
     * Perform mosaic pixelation on a [Bitmap].
     */
    fun mosaicBlur(src: Bitmap, pixelSize: Int): Bitmap {
        val size = pixelSize.coerceAtLeast(2)
        val scaledW = (src.width / size).coerceAtLeast(1)
        val scaledH = (src.height / size).coerceAtLeast(1)

        val small = Bitmap.createScaledBitmap(src, scaledW, scaledH, false)
        val pixelated = Bitmap.createScaledBitmap(small, src.width, src.height, false)

        if (small != src && !small.isRecycled) {
            small.recycle()
        }
        return pixelated
    }

    private fun boxBlur(src: Bitmap, range: Int): Bitmap {
        val r = range.coerceAtLeast(1)
        val width = src.width
        val height = src.height
        val pixels = IntArray(width * height)
        src.getPixels(pixels, 0, width, 0, 0, width, height)

        val outPixels = IntArray(width * height)

        for (y in 0 until height) {
            val yOffset = y * width
            var rSum = 0; var gSum = 0; var bSum = 0; var aSum = 0
            var count = 0

            for (x in -r..r) {
                val xi = x.coerceIn(0, width - 1)
                val p = pixels[yOffset + xi]
                aSum += (p ushr 24) and 0xFF
                rSum += (p ushr 16) and 0xFF
                gSum += (p ushr 8) and 0xFF
                bSum += p and 0xFF
                count++
            }

            for (x in 0 until width) {
                outPixels[yOffset + x] = (aSum / count shl 24) or
                        (rSum / count shl 16) or
                        (gSum / count shl 8) or
                        (bSum / count)

                val removeX = (x - r).coerceIn(0, width - 1)
                val addX = (x + r + 1).coerceIn(0, width - 1)
                val pRem = pixels[yOffset + removeX]
                val pAdd = pixels[yOffset + addX]

                aSum += ((pAdd ushr 24) and 0xFF) - ((pRem ushr 24) and 0xFF)
                rSum += ((pAdd ushr 16) and 0xFF) - ((pRem ushr 16) and 0xFF)
                gSum += ((pAdd ushr 8) and 0xFF) - ((pRem ushr 8) and 0xFF)
                bSum += (pAdd and 0xFF) - (pRem and 0xFF)
            }
        }

        val finalPixels = IntArray(width * height)
        for (x in 0 until width) {
            var rSum = 0; var gSum = 0; var bSum = 0; var aSum = 0
            var count = 0

            for (y in -r..r) {
                val yi = y.coerceIn(0, height - 1)
                val p = outPixels[yi * width + x]
                aSum += (p ushr 24) and 0xFF
                rSum += (p ushr 16) and 0xFF
                gSum += (p ushr 8) and 0xFF
                bSum += p and 0xFF
                count++
            }

            for (y in 0 until height) {
                finalPixels[y * width + x] = (aSum / count shl 24) or
                        (rSum / count shl 16) or
                        (gSum / count shl 8) or
                        (bSum / count)

                val removeY = (y - r).coerceIn(0, height - 1)
                val addY = (y + r + 1).coerceIn(0, height - 1)
                val pRem = outPixels[removeY * width + x]
                val pAdd = outPixels[addY * width + x]

                aSum += ((pAdd ushr 24) and 0xFF) - ((pRem ushr 24) and 0xFF)
                rSum += ((pAdd ushr 16) and 0xFF) - ((pRem ushr 16) and 0xFF)
                gSum += ((pAdd ushr 8) and 0xFF) - ((pRem ushr 8) and 0xFF)
                bSum += (pAdd and 0xFF) - (pRem and 0xFF)
            }
        }

        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(finalPixels, 0, width, 0, 0, width, height)
        return result
    }

    private fun cropRegion(src: Bitmap, rect: RectF): Bitmap? {
        val x = rect.left.toInt().coerceIn(0, src.width - 1)
        val y = rect.top.toInt().coerceIn(0, src.height - 1)
        val w = rect.width().toInt().coerceIn(1, src.width - x)
        val h = rect.height().toInt().coerceIn(1, src.height - y)
        return try {
            Bitmap.createBitmap(src, x, y, w, h)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun drawMaskedBitmap(canvas: Canvas, patch: Bitmap, dstRect: RectF, path: Path, featherPercent: Int) {
        val radius = minOf(dstRect.width(), dstRect.height()) * featherPercent.coerceIn(0, 100) / 100f * 0.12f
        if (radius <= 0f) {
            canvas.save()
            canvas.clipPath(path)
            canvas.drawBitmap(patch, null, dstRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
            return
        }
        val width = dstRect.width().toInt().coerceAtLeast(1)
        val height = dstRect.height().toInt().coerceAtLeast(1)
        val localPath = Path(path).apply {
            transform(Matrix().apply { setTranslate(-dstRect.left, -dstRect.top) })
        }
        val mask = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val maskCanvas = Canvas(mask)
        maskCanvas.drawPath(localPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
            maskFilter = BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL)
        })
        val scaledPatch = if (patch.width == width && patch.height == height) patch
            else Bitmap.createScaledBitmap(patch, width, height, true)
        val sourcePixels = IntArray(width * height)
        val maskPixels = IntArray(width * height)
        scaledPatch.getPixels(sourcePixels, 0, width, 0, 0, width, height)
        mask.getPixels(maskPixels, 0, width, 0, 0, width, height)
        for (i in sourcePixels.indices) {
            val alpha = (sourcePixels[i] ushr 24) * (maskPixels[i] ushr 24) / 255
            sourcePixels[i] = (sourcePixels[i] and 0x00ffffff) or (alpha shl 24)
        }
        val feathered = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        feathered.setPixels(sourcePixels, 0, width, 0, 0, width, height)
        canvas.drawBitmap(feathered, null, dstRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        if (scaledPatch !== patch) scaledPatch.recycle()
        feathered.recycle()
        mask.recycle()
    }

    private fun clampRect(rect: RectF, maxW: Int, maxH: Int): RectF {
        return RectF(
            rect.left.coerceIn(0f, maxW.toFloat()),
            rect.top.coerceIn(0f, maxH.toFloat()),
            rect.right.coerceIn(0f, maxW.toFloat()),
            rect.bottom.coerceIn(0f, maxH.toFloat())
        )
    }
}
