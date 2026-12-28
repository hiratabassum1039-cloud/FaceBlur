package com.example.faceblur

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.view.MotionEvent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.faceblur.core.SessionRenderer
import com.example.faceblur.model.EditRegion
import com.example.faceblur.model.EditSession
import com.example.faceblur.ui.widget.RegionOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImageEffectsTest {
    @Test fun effectsChangeSelectedPixels() {
        val input = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        for (y in 0 until 64) for (x in 0 until 64)
            input.setPixel(x, y, Color.rgb(x*4, y*4, (x+y)*2))
        val region = EditRegion(left=0.25f, top=0.25f, right=0.75f, bottom=0.75f)
        try {
            for (effect in listOf("GAUSSIAN", "MOSAIC", "COLOR_TINT", "BACKGROUND_BLUR")) {
                val session = EditSession(faces=listOf(region), selected=setOf(region.id),
                    effect=effect, intensity=75, shape="RECTANGLE")
                val result = SessionRenderer.render(input, session)
                try {
                    assertFalse(effect, input.sameAs(result))
                    if (effect == "BACKGROUND_BLUR") assertEquals(input.getPixel(32,32), result.getPixel(32,32))
                    else assertEquals(input.getPixel(0,0), result.getPixel(0,0))
                } finally { if (result !== input) result.recycle() }
            }
        } finally { input.recycle() }
    }

    @Test fun drawingMapsIntoUprightMediaCoordinates() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val overlay = RegionOverlay(context)
            overlay.mediaWidth=200; overlay.mediaHeight=100; overlay.drawing=true
            overlay.layout(0, 0, 200, 200)
            var region: EditRegion? = null
            overlay.onStroke = { region=it }
            val event = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 100f, 100f, 0)
            try { overlay.onTouchEvent(event) } finally { event.recycle() }
            assertNotNull(region)
            val r = region!!
            assertEquals(0.5f, (r.left+r.right)/2, 0.02f)
            assertEquals(0.5f, (r.top+r.bottom)/2, 0.02f)
        }
    }
}