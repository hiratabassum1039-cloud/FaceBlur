package com.example.faceblur.core

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import com.example.faceblur.model.EditRegion
import com.example.faceblur.model.EditSession
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.util.UUID

/** CPU YUV pipeline. Unsupported codecs fail before publishing any output. */
class VideoExportPipeline(private val context: Context) {
    suspend fun export(session: EditSession, progress: (Int, Int) -> Unit): File {
        require(session.effect != "BACKGROUND_BLUR") { "Background blur is unavailable for video" }
        require(session.analysisPath.isNotBlank() && File(session.analysisPath).isFile) { "Analyze the video again" }
        require(session.selectiveSafe || session.selected.size == session.faces.size || session.selected.isEmpty()) {
            "Face association is uncertain. Select all faces or analyze another video."
        }
        require(session.blurEntireVideo || session.regions().isNotEmpty()) { "Select a face or draw a region first" }
        val uri=Uri.parse(session.uri)
        val info=VideoFrames.info(context,uri)
        val timeline=VideoAnalysisTimeline.load(session.analysisPath)
        timeline.metadata?.let { analyzed ->
            require(info.width==analyzed.width && info.height==analyzed.height && info.rotation==analyzed.rotation &&
                (analyzed.durationUs==0L || info.durationUs==0L || kotlin.math.abs(info.durationUs-analyzed.durationUs)<500_000L)) {
                "Video changed after analysis. Analyze it again."
            }
        }
        val (width, height) = outputDimensions(info.width, info.height, session.videoResolution)
        require(width % 2 == 0 && height % 2 == 0) { "Video dimensions must be even for this encoder" }
        val frameRate = session.videoFrameRate.coerceIn(24, 60)
        val estimatedFrames = if (info.durationUs > 0L)
            ((info.durationUs * frameRate + 999_999L) / 1_000_000L).toInt().coerceAtLeast(1)
            else info.frames.coerceAtLeast(1)
        val file=File(context.cacheDir,"export-" + UUID.randomUUID() + ".mp4")
        var encoder: MediaCodec?=null; var muxer: MediaMuxer?=null
        var started=false
        try {
            val format=MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC,width,height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE,(width.toLong()*height*5).coerceIn(2_000_000,40_000_000).toInt())
                setInteger(MediaFormat.KEY_FRAME_RATE,frameRate)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,2)
            }
            val enc=MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC); encoder=enc
            enc.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE); enc.start()
            val mux=MediaMuxer(file.absolutePath,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4); muxer=mux
            var videoTrack=-1
            val audioTracks=mutableListOf<Pair<Int,Int>>()
            val audioProbe=MediaExtractor()
            try {
                audioProbe.setDataSource(context,uri,null)
                for (i in 0 until audioProbe.trackCount) {
                    val f=audioProbe.getTrackFormat(i)
                    if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true)
                        audioTracks.add(i to mux.addTrack(f))
                }
            } finally { audioProbe.release() }
            val bi=MediaCodec.BufferInfo()
            var eos=false
            fun drain(wait: Boolean) {
                var idle=0
                while (!eos) {
                    val out=enc.dequeueOutputBuffer(bi,if (wait) 10000 else 0)
                    when {
                        out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            check(!started) { "Encoder format changed twice" }
                            videoTrack=mux.addTrack(enc.outputFormat); mux.start(); started=true
                        }
                        out >= 0 -> {
                            val buffer=enc.getOutputBuffer(out) ?: error("Encoder output unavailable")
                            if (bi.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) bi.size=0
                            if (bi.size>0) {
                                check(started && videoTrack >= 0)
                                buffer.position(bi.offset); buffer.limit(bi.offset+bi.size)
                                mux.writeSampleData(videoTrack,buffer,bi)
                            }
                            eos=bi.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                            enc.releaseOutputBuffer(out,false); idle=0
                        }
                        else -> {
                            if (!wait) return
                            check(++idle < 3000) { "Video encoder stalled" }
                        }
                    }
                }
            }
            var count=0
            VideoFrames.decode(context,uri,width,height,frameRate) { time, bitmap ->
                    currentCoroutineContext().ensureActive()
                    val faces=timeline.regionsAt(time)
                    val masks=if (session.blurEntireVideo) listOf(EditRegion(
                        id="entire-video",left=0f,top=0f,right=1f,bottom=1f
                    )) else faces.filter { it.id in session.selected } + session.manual
                    check(bitmap.width==width && bitmap.height==height) { "Video dimensions changed" }
                    val processingSession=session.copy(
                        shape=if (session.blurEntireVideo || session.videoShape == "RECTANGLE") "RECTANGLE" else "OVAL"
                    )
                    val output=SessionRenderer.render(bitmap,processingSession,masks)
                    try {
                        var index=enc.dequeueInputBuffer(10000); var tries=0
                        while (index < 0) {
                            currentCoroutineContext().ensureActive(); drain(false)
                            check(++tries < 3000) { "Video encoder stalled" }
                            index=enc.dequeueInputBuffer(10000)
                        }
                        val image=enc.getInputImage(index) ?: error("Encoder does not accept YUV images")
                        fillYuv(image,output)
                        enc.queueInputBuffer(index,0,width*height*3/2,time,0)
                        drain(false)
                    } finally { if (output !== bitmap) output.recycle() }
                    count++; progress(count,estimatedFrames)
            }
            check(count>0) { "Analysis does not match the source" }
            var end=enc.dequeueInputBuffer(10000); var tries=0
            while (end < 0) {
                currentCoroutineContext().ensureActive(); drain(false)
                check(++tries < 3000) { "Encoder did not accept end of stream" }
                end=enc.dequeueInputBuffer(10000)
            }
            enc.queueInputBuffer(end,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM); drain(true)
            check(started) { "Encoder produced no video" }
            for ((source,destination) in audioTracks) {
                val audio=MediaExtractor()
                try {
                    audio.setDataSource(context,uri,null); audio.selectTrack(source)
                    val f=audio.getTrackFormat(source)
                    val size=if (f.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) f.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) else 256*1024
                    require(size in 1..16_777_216) { "Unsupported audio sample size" }
                    val data=ByteBuffer.allocateDirect(size.coerceAtLeast(256*1024))
                    val audioInfo=MediaCodec.BufferInfo()
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        data.clear(); val n=audio.readSampleData(data,0)
                        if (n<0) break
                        check(audio.sampleFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED == 0) { "Encrypted audio is unsupported" }
                        audioInfo.set(0,n,audio.sampleTime,0)
                        data.position(0); data.limit(n); mux.writeSampleData(destination,data,audioInfo)
                        audio.advance()
                    }
                } finally { audio.release() }
            }
            mux.stop(); started=false
            check(file.length()>0) { "Empty encoded video" }
            return file
        } catch (e: Exception) { file.delete(); throw e }
        finally {
            encoder?.let { runCatching { it.stop() }; it.release() }
            muxer?.let { if (started) runCatching { it.stop() }; it.release() }
        }
    }
    private fun outputDimensions(width: Int, height: Int, resolution: String): Pair<Int, Int> {
        val maxSide = when (resolution) {
            "720p" -> 1280f
            "4K" -> 3840f
            else -> 1920f
        }
        val scale = maxSide / maxOf(width, height).coerceAtLeast(1)
        fun even(value: Float) = (value.toInt().coerceAtLeast(2) and -2)
        return even(width * scale) to even(height * scale)
    }
    private fun fillYuv(image: android.media.Image, bitmap: Bitmap) {
        val planes=image.planes
        check(planes.size==3) { "Encoder pixel format unsupported" }
        val w=bitmap.width; val h=bitmap.height
        val pixels=IntArray(w*h); bitmap.getPixels(pixels,0,w,0,0,w,h)
        val buffers=planes.map { it.buffer }; val offsets=buffers.map { it.position() }
        fun put(p: Int,x: Int,y: Int,value: Int) {
            buffers[p].put(offsets[p]+y*planes[p].rowStride+x*planes[p].pixelStride,value.coerceIn(0,255).toByte())
        }
        for (y in 0 until h) for (x in 0 until w) {
            val c=pixels[y*w+x]; val r=c shr 16 and 255; val g=c shr 8 and 255; val b=c and 255
            put(0,x,y,((66*r+129*g+25*b+128) shr 8)+16)
            if (x%2==0 && y%2==0) {
                put(1,x/2,y/2,((-38*r-74*g+112*b+128) shr 8)+128)
                put(2,x/2,y/2,((112*r-94*g-18*b+128) shr 8)+128)
            }
        }
    }
}
