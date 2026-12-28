package com.example.faceblur.ui.widget

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Shader
import android.graphics.drawable.Drawable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Scales the Figma hero gradient with the card's current bounds. */
class HomeHeroGradientDrawable(density: Float) : Drawable() {
    private val radius = 10f * density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onBoundsChange(bounds: android.graphics.Rect) {
        super.onBoundsChange(bounds)
        val angle = Math.toRadians(235.3366)
        val dx = sin(angle).toFloat()
        val dy = -cos(angle).toFloat()
        val length = abs(bounds.width() * dx) + abs(bounds.height() * dy)
        val cx = bounds.exactCenterX()
        val cy = bounds.exactCenterY()
        if (length > 0f) {
            val start = -0.52381f * length
            val end = 0.5891f * length
            paint.shader = LinearGradient(
                cx + dx * start, cy + dy * start, cx + dx * end, cy + dy * end,
                Color.rgb(205, 169, 255), Color.rgb(132, 44, 255), Shader.TileMode.CLAMP
            )
        }
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        canvas.drawRoundRect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(), radius, radius, paint)
    }

    override fun getOutline(outline: Outline) = outline.setRoundRect(bounds, radius)
    override fun setAlpha(alpha: Int) { paint.alpha = alpha; invalidateSelf() }
    override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter; invalidateSelf() }
    @Suppress("DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
