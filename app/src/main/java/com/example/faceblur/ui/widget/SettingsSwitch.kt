package com.example.faceblur.ui.widget

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import androidx.annotation.DrawableRes
import androidx.appcompat.widget.AppCompatCheckBox
import com.example.faceblur.R

/** A checkable control with the Settings switch artwork and switch accessibility semantics. */
class SettingsSwitch @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    AppCompatCheckBox(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var artwork = BitmapFactory.decodeResource(resources, R.drawable.settings_switch_auto)
    private val density = resources.displayMetrics.density

    fun setArtwork(@DrawableRes resource: Int) {
        artwork = BitmapFactory.decodeResource(resources, resource)
        invalidate()
    }

    override fun setChecked(checked: Boolean) {
        super.setChecked(checked)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = 36f * density
        val h = 19f * density
        val bounds = RectF((width - w) / 2, (height - h) / 2, (width + w) / 2, (height + h) / 2)
        if (isChecked) {
            paint.color = Color.WHITE
            canvas.drawBitmap(artwork, null, bounds, paint)
        } else {
            paint.color = Color.rgb(213, 213, 213)
            canvas.drawRoundRect(bounds, h / 2, h / 2, paint)
            paint.color = Color.WHITE
            val x = if (layoutDirection == LAYOUT_DIRECTION_RTL) bounds.right - h / 2 else bounds.left + h / 2
            canvas.drawCircle(x, bounds.centerY(), 7f * density, paint)
        }
    }

    override fun getAccessibilityClassName(): CharSequence = "android.widget.Switch"
}
