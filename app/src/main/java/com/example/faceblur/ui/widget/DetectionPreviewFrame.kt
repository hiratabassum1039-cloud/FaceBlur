package com.example.faceblur.ui.widget

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout

/** Both states use the same crop and corner treatment with the frame proportions in Figma. */
class DetectionPreviewFrame @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : FrameLayout(context, attrs) {
    var videoAnalysis = false
        set(value) {
            if (field != value) {
                field = value
                requestLayout()
            }
        }

    var errorState = false
        set(value) {
            if (field != value) {
                field = value
                requestLayout()
            }
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = View.MeasureSpec.getSize(widthMeasureSpec)
        val ratio = when {
            videoAnalysis -> 244f / 358f
            errorState -> 384f / 358f
            else -> 291f / 358f
        }
        val h = (w * ratio).toInt()
        super.onMeasure(widthMeasureSpec, View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
    }
}
