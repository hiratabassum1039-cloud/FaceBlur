package com.example.faceblur

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.faceblur.core.ImageGalleryWriter
import com.example.faceblur.core.ImageMediaLoader
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GalleryExportTest {
    @Test fun pngAndJpegPublishReadableImages() {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val image=Bitmap.createBitmap(32,24,Bitmap.Config.ARGB_8888)
        try {
            for (format in listOf("JPEG","PNG")) {
                val uri=ImageGalleryWriter.save(context,image,format)
                try {
                    val decoded=ImageMediaLoader(context).load(uri)
                    assertEquals(32,decoded.width); assertEquals(24,decoded.height)
                    decoded.recycle()
                    assertEquals(if (format=="PNG") "image/png" else "image/jpeg",context.contentResolver.getType(uri))
                } finally { context.contentResolver.delete(uri,null,null) }
            }
        } finally { image.recycle() }
    }
}