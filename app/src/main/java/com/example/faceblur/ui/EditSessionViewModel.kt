package com.example.faceblur.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.faceblur.core.ImageGalleryWriter
import com.example.faceblur.core.ImageMediaLoader
import com.example.faceblur.core.MediaExportHelper
import com.example.faceblur.core.SessionRenderer
import com.example.faceblur.model.EditSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

data class ExportNotice(val uri: String? = null, val error: String? = null, val warning: String? = null)

class EditSessionViewModel(private val saved: SavedStateHandle) : ViewModel() {
    var session: EditSession = runCatching {
        saved.get<String>("session")?.let(EditSession::fromJson)
    }.getOrNull()?.let { if (it.status == "EXPORTING" || it.status == "COMMITTING") it.copy(status="INTERRUPTED") else it } ?: EditSession()
        private set
    private val notices = MutableLiveData<ExportNotice?>()
    val exportNotice: LiveData<ExportNotice?> = notices
    fun consumeNotice() { notices.value = null }
    fun update(value: EditSession) {
        session = value
        saved["session"] = value.toJson()
    }
    fun reset(value: EditSession = EditSession()) = update(value)

    private var videoJob: kotlinx.coroutines.Job? = null
    private val progressState = MutableLiveData<String?>()
    val progress: LiveData<String?> = progressState
    private val videoProgressPercentState = MutableLiveData(0)
    val videoProgressPercent: LiveData<Int> = videoProgressPercentState
    fun cancelVideoExport() {
        if (session.status == "EXPORTING") videoJob?.cancel()
    }
    fun exportVideo(context: Context) {
        if (session.status == "EXPORTING" || session.status == "COMMITTING") return
        val source=session.copy(status="EXPORTING",resultUri="")
        update(source)
        progressState.value="Starting video…"
        videoProgressPercentState.value=0
        val app=context.applicationContext
        videoJob=viewModelScope.launch {
            var file: java.io.File? = null
            try {
                file=withContext(Dispatchers.IO) {
                    com.example.faceblur.core.VideoExportPipeline(app).export(source) { count,total ->
                        progressState.postValue("Processing frame " + count + if (total>0) " / " + total else "")
                        videoProgressPercentState.postValue(if (total > 0) (count * 99 / total).coerceIn(0, 99) else 0)
                    }
                }
                update(source.copy(status="COMMITTING"))
                progressState.value="Saving video…"
                val output=file
                val uri=withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                    val savedUri=com.example.faceblur.core.VideoGalleryWriter.save(app,output)
                    MediaExportHelper().registerSavedVideo(app,output,savedUri,"FaceBlur_" + UUID.randomUUID(),
                        source.selected.size,source.effect)
                    savedUri.toString()
                }
                update(source.copy(status="DONE",resultUri=uri))
                videoProgressPercentState.value=100
                progressState.value="Export complete"
                notices.value=ExportNotice(uri=uri)
            } catch (e: kotlinx.coroutines.CancellationException) {
                update(source.copy(status="CANCELLED"))
                videoProgressPercentState.value=0
                throw e
            } catch (e: Exception) {
                Log.e("EditSessionViewModel", "Video export failed", e)
                update(source.copy(status="ERROR"))
                videoProgressPercentState.value=0
                notices.value=ExportNotice(error=e.message?.takeIf { it.isNotBlank() } ?: "Video export failed")
            } finally { file?.delete(); progressState.value=null }
        }
    }

    fun exportImage(context: Context, format: String) {
        if (session.status == "EXPORTING") return
        val source = session.copy(format=format, status="EXPORTING", resultUri="")
        update(source)
        val app = context.applicationContext
        progressState.value="Rendering image…"
        viewModelScope.launch {
            try {
                require(source.effect == "BACKGROUND_BLUR" || source.regions().isNotEmpty()) {
                    "Select a face or draw a region first"
                }
                var warning: String? = null
                val uri = withContext(Dispatchers.IO) {
                    val bitmap = ImageMediaLoader(app).load(Uri.parse(source.uri), null)
                    try {
                        val output = SessionRenderer.render(bitmap, source)
                        try {
                            val savedUri = ImageGalleryWriter.save(app, output, format)
                            MediaExportHelper().registerSavedImage(app, output, savedUri,
                                "FaceBlur_" + UUID.randomUUID(), source.regions().size, source.effect)
                            if (com.example.faceblur.core.AppPreferences(app).saveOriginal) {
                                try { ImageGalleryWriter.save(app, bitmap, format, original=true) }
                                catch (e: Exception) { warning="The edited image was saved, but the original could not be saved." }
                            }
                            savedUri.toString()
                        } finally { if (output !== bitmap) output.recycle() }
                    } finally { bitmap.recycle() }
                }
                update(source.copy(status="DONE", resultUri=uri))
                notices.value = ExportNotice(uri=uri, warning=warning)
            } catch (e: Exception) {
                update(source.copy(status="ERROR"))
                notices.value = ExportNotice(error=e.message ?: "Export failed")
            } finally { progressState.value=null }
        }
    }
}
