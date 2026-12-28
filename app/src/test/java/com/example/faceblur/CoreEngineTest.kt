package com.example.faceblur

import com.example.faceblur.core.BlurOptions
import com.example.faceblur.core.BlurType
import com.example.faceblur.core.ImageBlurProcessor
import com.example.faceblur.core.MaskShape
import com.example.faceblur.model.MediaType
import com.example.faceblur.model.RecentEditItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CoreEngineTest {

    @Test
    fun recentEditItem_jsonSerialization_isCorrect() {
        val originalItem = RecentEditItem(
            id = "test-id-123",
            title = "Sample Image Blur",
            mediaType = MediaType.IMAGE,
            filePath = "/path/to/image.jpg",
            timestamp = 1700000000000L,
            thumbnailPath = "/path/to/thumb.jpg",
            fileSize = 1024500L,
            faceCount = 3,
            blurType = "GAUSSIAN"
        )

        val jsonObject = originalItem.toJsonObject()
        assertEquals("test-id-123", jsonObject.getString("id"))
        assertEquals("Sample Image Blur", jsonObject.getString("title"))
        assertEquals("IMAGE", jsonObject.getString("mediaType"))

        val deserializedItem = RecentEditItem.fromJsonObject(jsonObject)
        assertEquals(originalItem.id, deserializedItem.id)
        assertEquals(originalItem.title, deserializedItem.title)
        assertEquals(originalItem.mediaType, deserializedItem.mediaType)
        assertEquals(originalItem.filePath, deserializedItem.filePath)
        assertEquals(originalItem.timestamp, deserializedItem.timestamp)
        assertEquals(originalItem.thumbnailPath, deserializedItem.thumbnailPath)
        assertEquals(originalItem.fileSize, deserializedItem.fileSize)
        assertEquals(originalItem.faceCount, deserializedItem.faceCount)
        assertEquals(originalItem.blurType, deserializedItem.blurType)
    }

    @Test
    fun recentEditItem_nullThumbnail_handlesCorrectly() {
        val item = RecentEditItem(
            title = "Null Thumb Test",
            mediaType = MediaType.VIDEO,
            filePath = "/path/to/video.mp4"
        )

        val json = item.toJsonObject()
        val deserialized = RecentEditItem.fromJsonObject(json)
        assertNull(deserialized.thumbnailPath)
        assertEquals(MediaType.VIDEO, deserialized.mediaType)
    }

    @Test
    fun blurOptions_defaultValues_areCorrect() {
        val options = BlurOptions()
        assertEquals(BlurType.GAUSSIAN, options.blurType)
        assertEquals(25f, options.radius, 0.01f)
        assertEquals(20, options.pixelSize)
        assertEquals(MaskShape.OVAL, options.shape)
    }

    @Test
    fun imageBlurProcessor_instanceCreation_succeeds() {
        val processor = ImageBlurProcessor()
        assertNotNull(processor)
    }
}
