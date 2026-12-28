package com.example.faceblur.ui.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.example.faceblur.R

/** The two original Figma portrait layers, aligned to the hero's right-side image frame. */
class HomeHeroPortraitView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {
    private val portrait = BitmapFactory.decodeResource(resources, R.drawable.home_portrait)
    private val pixelPortrait = BitmapFactory.decodeResource(resources, R.drawable.home_portrait_pixel)
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 2f
        pathEffect = DashPathEffect(floatArrayOf(24f, 20f), 0f)
    }
    private val crop = Path()

    private fun drawCover(canvas: Canvas, bitmap: Bitmap, target: RectF) {
        val scale = maxOf(target.width() / bitmap.width, target.height() / bitmap.height)
        val w = bitmap.width * scale
        val h = bitmap.height * scale
        val dest = RectF(target.centerX() - w / 2, target.centerY() - h / 2,
            target.centerX() + w / 2, target.centerY() + h / 2)
        canvas.drawBitmap(bitmap, null, dest, imagePaint)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return
        val outer = canvas.save()
        canvas.scale(width / 183f, height / 206f)
        canvas.clipRect(0f, 0f, 183f, 206f)
        val base = canvas.save()
        canvas.clipRect(0f, 0f, 183f, 206f)
        drawCover(canvas, portrait, RectF(-3.2f, -23.4f, 219.8f, 298.6f))
        canvas.restoreToCount(base)

        val face = canvas.save()
        crop.reset()
        crop.addRoundRect(RectF(77f, 41f, 131f, 103f), 20f, 20f, Path.Direction.CW)
        canvas.clipPath(crop)
        drawCover(canvas, pixelPortrait, RectF(-22.05f, -24.38f, 234.17f, 297.79f))
        canvas.restoreToCount(face)

        canvas.drawRoundRect(RectF(63f, 24f, 149f, 110f), 8f, 8f, framePaint)
        canvas.restoreToCount(outer)
    }
}
