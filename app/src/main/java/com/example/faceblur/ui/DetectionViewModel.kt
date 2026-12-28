package com.example.faceblur.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.faceblur.core.AppPreferences
import com.example.faceblur.core.FaceDetectorHelper
import com.example.faceblur.core.ImageMediaLoader
import com.example.faceblur.core.PreviewMedia
import com.example.faceblur.core.VideoFaceAnalyzer
import com.example.faceblur.model.EditRegion
import com.example.faceblur.model.EditSession
import com.example.faceblur.model.MediaType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class DetectionState {
    data object Idle : DetectionState()
    data class Scanning(
        val uri: String,
        val image: Bitmap? = null,
        val done: Int = 0,
        val total: Int = 0,
        val facesFound: Int = 0
    ) : DetectionState()
    data class Complete(val session: EditSession, val image: Bitmap, val manual: Boolean = false) : DetectionState()
    data class Failed(val session: EditSession, val image: Bitmap?, val message: String) : DetectionState()
}

/** Keeps one analysis alive across view recreation. ML Kit does not report image percentage. */
class DetectionViewModel : ViewModel() {
    private val mutableState = MutableStateFlow<DetectionState>(DetectionState.Idle)
    val state = mutableState.asStateFlow()
    private var job: Job? = null
    private var activeUri: String? = null

    fun start(context: Context, source: EditSession, retry: Boolean = false) {
        if (!retry && activeUri == source.uri && mutableState.value != DetectionState.Idle) return
        job?.cancel()
        activeUri = source.uri
        mutableState.value = DetectionState.Scanning(source.uri)
        val app = context.applicationContext
        job = viewModelScope.launch {
            var preview: Bitmap? = null
            var session = source.copy(faces = emptyList(), selected = emptySet(), manual = emptyList(), status = "")
            try {
                val uri = Uri.parse(source.uri)
                preview = withContext(Dispatchers.IO) { PreviewMedia.load(app, uri, source.type) }
                val image = preview
                mutableState.value = DetectionState.Scanning(source.uri, image)
                if (source.type == MediaType.VIDEO) {
                    val result = withContext(Dispatchers.IO) {
                        VideoFaceAnalyzer(app).analyze(uri) { done, total, facesFound ->
                            if (activeUri == source.uri) mutableState.value =
                                DetectionState.Scanning(source.uri, image, done, total, facesFound)
                        }
                    }
                    session = session.copy(width = result.width, height = result.height, rotation = result.rotation,
                        faces = result.faces, selected = result.faces.map { it.id }.toSet(), analysisPath = result.path,
                        selectiveSafe = result.selectiveSafe, status = "DETECTED")
                } else {
                    val info = withContext(Dispatchers.IO) { ImageMediaLoader(app).info(uri) }
                    session = session.copy(width = info.width, height = info.height, rotation = info.orientation)
                    if (!AppPreferences(app).autoDetect && source.action != "BACKGROUND") {
                        mutableState.value = DetectionState.Complete(session.copy(status = "DETECTED"), image, manual = true)
                        return@launch
                    }
                    val boxes = withContext(Dispatchers.IO) { FaceDetectorHelper().use { it.detectFaces(image) } }
                    val faces = boxes.mapNotNull { b ->
                        val l = (b.left / image.width).coerceIn(0f, 1f)
                        val t = (b.top / image.height).coerceIn(0f, 1f)
                        val r = (b.right / image.width).coerceIn(0f, 1f)
                        val d = (b.bottom / image.height).coerceIn(0f, 1f)
                        if (r > l && d > t) EditRegion(left = l, top = t, right = r, bottom = d) else null
                    }
                    session = session.copy(faces = faces, selected = faces.map { it.id }.toSet(), status = "DETECTED")
                }
                if (session.faces.isEmpty() && session.action != "BACKGROUND") {
                    mutableState.value = DetectionState.Failed(session.copy(status = "NO_FACES"), image, "No face detected")
                } else mutableState.value = DetectionState.Complete(session, image)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("DetectionViewModel", "Media analysis failed (${source.type})", e)
                mutableState.value = DetectionState.Failed(session.copy(status = "DETECTION_ERROR"), preview,
                    "Couldn’t analyze this media. Please try again.")
            }
        }
    }
}
