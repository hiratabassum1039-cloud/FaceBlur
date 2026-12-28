package com.example.faceblur.core

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import com.example.faceblur.model.EditRegion
import com.example.faceblur.model.EditSession
import com.example.faceblur.model.MediaType

object SessionRenderer {
    fun render(bitmap: Bitmap, session: EditSession, regions: List<EditRegion> = session.regions()): Bitmap {
        val type = runCatching { BlurType.valueOf(session.effect) }.getOrDefault(BlurType.GAUSSIAN)
        if (type == BlurType.COLOR_TINT && session.color == Color.TRANSPARENT) {
            return bitmap.copy(Bitmap.Config.ARGB_8888, true)
        }
        val rects = regions.map { RectF(it.left*bitmap.width,it.top*bitmap.height,it.right*bitmap.width,it.bottom*bitmap.height) }
        val opacity = (session.intensity.coerceIn(1,100)*255/100)
        val tint = (session.color and 0x00ffffff) or (opacity shl 24)
        val options=BlurOptions(type, radius=session.intensity.coerceIn(1,100)*0.8f,
            pixelSize=(session.intensity/2+2).coerceAtLeast(2), tintColor=tint,
            shape=if (session.shape == "RECTANGLE") MaskShape.RECTANGLE else MaskShape.OVAL,
            featherPercent=if (session.type == MediaType.VIDEO) session.videoFeather.coerceIn(0,100) else 0)
        return ImageBlurProcessor().processImage(bitmap,rects,options)
    }
}
