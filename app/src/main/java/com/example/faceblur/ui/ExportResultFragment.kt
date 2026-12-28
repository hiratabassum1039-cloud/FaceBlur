package com.example.faceblur.ui

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.graphics.Color
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.faceblur.R
import com.example.faceblur.core.ImageMediaLoader
import com.example.faceblur.databinding.FragmentExportResultBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class ExportResultFragment : Fragment() {
    private var _binding: FragmentExportResultBinding? = null
    private val binding get() = _binding!!
    private var player: VideoView? = null
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding=FragmentExportResultBinding.inflate(inflater,container,false); return binding.root
    }
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val args=arguments
        val uri=Uri.parse(args?.getString("resultUri") ?: args?.getString("filePath") ?: "")
        val video=args?.getString("mediaType") == "VIDEO"
        val preview=args?.getBoolean("previewOnly") == true
        if (video && !preview) {
            showVideoResult(uri)
            return
        }
        binding.tvTitle.text=if (preview) "Saved media" else "Export Result"
        binding.tvSavedStatus.text=if (preview) (args?.getString("title") ?: "Saved media") else "Saved to Gallery & Recent Edits"
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnHome.text=if (preview) "Back" else "Back to Home"
        binding.btnHome.setOnClickListener {
            if (preview) findNavController().navigateUp()
            else findNavController().popBackStack(R.id.FirstFragment,false)
        }
        binding.btnShare.isEnabled=false
        if (uri.scheme != "content" && uri.scheme != "file") {
            binding.tvSavedStatus.text="Media unavailable"; return
        }
        val ctx=requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val available=withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openFileDescriptor(uri,"r")?.use { true } ?: false }.getOrDefault(false)
            }
            if (!available) { binding.tvSavedStatus.text="This media is no longer available"; return@launch }
            binding.btnShare.isEnabled=true
            val bitmap=withContext(Dispatchers.IO) { runCatching { ImageMediaLoader(ctx).load(uri) }.getOrNull() }
            if (bitmap == null) { binding.tvSavedStatus.text="Image cannot be opened"; binding.btnShare.isEnabled=false }
            else binding.imgExportPreview.setImageBitmap(bitmap)
        }
        binding.btnShare.setOnClickListener {
            val intent=Intent(Intent.ACTION_SEND).apply {
                type="image/*"
                putExtra(Intent.EXTRA_STREAM,uri); clipData=ClipData.newRawUri("Media",uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent,"Share media"))
        }
    }

    private fun showVideoResult(uri: Uri) {
        binding.btnBack.visibility = View.GONE
        binding.tvTitle.visibility = View.GONE
        binding.cardExportPreview.visibility = View.GONE
        binding.tvSavedStatus.visibility = View.GONE
        binding.btnShare.visibility = View.GONE
        binding.btnHome.visibility = View.GONE
        binding.videoResultContainer.visibility = View.VISIBLE
        binding.videoResultTitle.text = SpannableString("Your Blurred Video").apply {
            setSpan(ForegroundColorSpan(Color.parseColor("#842CFF")), 13, length, 0)
        }
        binding.videoResultBack.setOnClickListener { findNavController().navigateUp() }
        binding.videoResultHome.setOnClickListener {
            findNavController().popBackStack(R.id.FirstFragment, false)
        }
        binding.videoResultSave.setOnClickListener {
            Toast.makeText(requireContext(), "This video is already saved to your gallery.", Toast.LENGTH_SHORT).show()
        }
        binding.videoResultCopyLink.setOnClickListener {
            Toast.makeText(requireContext(), "A share link is unavailable for this local video.", Toast.LENGTH_SHORT).show()
        }
        binding.videoResultShare.setOnClickListener {
            if (uri.scheme != "content" && uri.scheme != "file") {
                Toast.makeText(requireContext(), "The exported video is unavailable.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val intent=Intent(Intent.ACTION_SEND).apply {
                type="video/mp4"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData=ClipData.newRawUri("Blurred video", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Share video"))
        }
        if (uri.scheme != "content" && uri.scheme != "file") {
            Toast.makeText(requireContext(), "The exported video is unavailable.", Toast.LENGTH_LONG).show()
            binding.videoResultShare.isEnabled = false
            return
        }

        val videoView=VideoView(requireContext())
        player=videoView
        binding.videoResultMediaHost.addView(videoView, ViewGroup.LayoutParams(-1, -1))
        val controls=MediaController(requireContext())
        controls.setAnchorView(videoView)
        videoView.setMediaController(controls)
        videoView.setOnErrorListener { _, _, _ ->
            Toast.makeText(requireContext(), "This exported video cannot be played.", Toast.LENGTH_LONG).show()
            true
        }
        videoView.setVideoURI(uri)
        videoView.setOnPreparedListener { mediaPlayer ->
            fitVideoInsidePreview(videoView, mediaPlayer.videoWidth, mediaPlayer.videoHeight)
            videoView.seekTo(1)
        }
        binding.videoResultPlayOverlay.setOnClickListener {
            videoView.start()
            binding.videoResultPlayOverlay.visibility = View.GONE
            controls.show(0)
        }
        videoView.setOnClickListener {
            if (videoView.isPlaying) videoView.pause() else videoView.start()
            binding.videoResultPlayOverlay.visibility = if (videoView.isPlaying) View.GONE else View.VISIBLE
        }
        videoView.setOnCompletionListener {
            binding.videoResultPlayOverlay.visibility = View.VISIBLE
            videoView.seekTo(0)
        }
    }

    /** Center the decoded video at its own aspect ratio inside the fixed Figma preview card. */
    private fun fitVideoInsidePreview(videoView: VideoView, videoWidth: Int, videoHeight: Int) {
        val host = binding.videoResultMediaHost
        if (videoWidth <= 0 || videoHeight <= 0) return

        host.post {
            if (_binding == null || host.width <= 0 || host.height <= 0) return@post
            val scale = minOf(
                host.width.toDouble() / videoWidth,
                host.height.toDouble() / videoHeight
            )
            val fittedWidth = (videoWidth * scale).roundToInt().coerceAtLeast(1)
            val fittedHeight = (videoHeight * scale).roundToInt().coerceAtLeast(1)
            videoView.layoutParams = FrameLayout.LayoutParams(
                fittedWidth,
                fittedHeight,
                Gravity.CENTER
            )
        }
    }

    override fun onDestroyView() { player?.stopPlayback(); player=null; _binding=null; super.onDestroyView() }
}
