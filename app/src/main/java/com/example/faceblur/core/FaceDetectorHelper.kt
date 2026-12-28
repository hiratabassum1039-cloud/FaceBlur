package com.example.faceblur.core

import android.graphics.Bitmap
import android.graphics.RectF
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class FaceObservation(val bounds: RectF, val trackingId: Int?)

/**
 * Helper class for detecting faces asynchronously in [Bitmap] images using ML Kit Face Detection.
 */
class FaceDetectorHelper(
    performanceMode: Int = FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE,
    minFaceSize: Float = 0.15f,
    enableTracking: Boolean = false
) : AutoCloseable {

    private val options: FaceDetectorOptions = FaceDetectorOptions.Builder()
        .setPerformanceMode(performanceMode)
        .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
        .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
        .setMinFaceSize(minFaceSize)
        .apply {
            if (enableTracking) {
                enableTracking()
            }
        }
        .build()

    private val detector: FaceDetector = FaceDetection.getClient(options)

    /**
     * Asynchronously detects faces in a [Bitmap] and returns a list of bounding boxes as [RectF].
     */
    suspend fun detectFaces(bitmap: Bitmap, rotationDegrees: Int = 0): List<RectF> {
        val inputImage = InputImage.fromBitmap(bitmap, rotationDegrees)
        return suspendCancellableCoroutine { continuation ->
            detector.process(inputImage)
                .addOnSuccessListener { faces ->
                    val rectList = faces.map { face ->
                        RectF(face.boundingBox)
                    }
                    continuation.resume(rectList)
                }
                .addOnFailureListener { exception ->
                    continuation.resumeWithException(exception)
                }
        }
    }

    /** Returns the same ML Kit boxes with tracker IDs when tracking was enabled. */
    suspend fun detectObservations(bitmap: Bitmap, rotationDegrees: Int = 0): List<FaceObservation> {
        val inputImage = InputImage.fromBitmap(bitmap, rotationDegrees)
        return suspendCancellableCoroutine { continuation ->
            detector.process(inputImage)
                .addOnSuccessListener { faces ->
                    val result = faces.map { face -> FaceObservation(RectF(face.boundingBox), face.trackingId) }
                    if (continuation.isActive) continuation.resume(result)
                }
                .addOnFailureListener { exception ->
                    if (continuation.isActive) continuation.resumeWithException(exception)
                }
        }
    }

    /**
     * Callback-based face detection helper.
     */
    fun detectFacesAsync(
        bitmap: Bitmap,
        rotationDegrees: Int = 0,
        onSuccess: (List<RectF>) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val inputImage = InputImage.fromBitmap(bitmap, rotationDegrees)
        detector.process(inputImage)
            .addOnSuccessListener { faces ->
                val rectList = faces.map { RectF(it.boundingBox) }
                onSuccess(rectList)
            }
            .addOnFailureListener { exception ->
                onFailure(exception)
            }
    }

    override fun close() {
        try {
            detector.close()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
