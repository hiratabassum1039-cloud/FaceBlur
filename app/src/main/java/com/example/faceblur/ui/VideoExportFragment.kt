package com.example.faceblur.ui

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.navigation.navGraphViewModels
import com.example.faceblur.R
import com.example.faceblur.core.VideoFrames
import com.example.faceblur.core.VideoInfo
import com.example.faceblur.databinding.FragmentVideoExportBinding
import com.example.faceblur.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

class VideoExportFragment : Fragment() {
    private var _binding: FragmentVideoExportBinding? = null
    private val binding get() = _binding!!
    private val model: EditSessionViewModel by navGraphViewModels(R.id.nav_graph)
    private var sourceInfo: VideoInfo? = null
    private var supportedResolutions = setOf("720p")

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentVideoExportBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.videoExportBack.setOnClickListener { findNavController().navigateUp() }
        binding.videoExportButton.setOnClickListener {
            val session = model.session
            if (session.status == "EXPORTING" || session.status == "COMMITTING") return@setOnClickListener
            model.exportVideo(requireContext().applicationContext)
        }
        binding.videoExportCancel.setOnClickListener { model.cancelVideoExport() }
        binding.videoResolution720.setOnClickListener { chooseResolution("720p") }
        binding.videoResolution1080.setOnClickListener { chooseResolution("1080p") }
        binding.videoResolution4k.setOnClickListener { chooseResolution("4K") }

        model.progress.observe(viewLifecycleOwner) { value ->
            val running = model.session.status == "EXPORTING" || model.session.status == "COMMITTING"
            binding.videoExportStatus.text = when {
                value == null && running -> "Exporting…"
                value == null && model.session.status == "DONE" -> "Export complete"
                value == null -> "Ready to export"
                value.startsWith("Processing frame") -> "Exporting…"
                value == "Saving video…" -> "Saving video…"
                else -> value
            }
            binding.videoExportCancel.visibility = if (model.session.status == "EXPORTING") View.VISIBLE else View.GONE
            binding.videoExportButton.isEnabled = !running
            binding.videoExportButton.alpha = if (running) 0.72f else 1f
            binding.videoExportButton.text = if (running) "Exporting Video…" else "Export Blurred Video"
        }
        model.videoProgressPercent.observe(viewLifecycleOwner) { percent ->
            val value = percent.coerceIn(0, 100)
            binding.videoExportProgressRing.progress = value
            binding.videoExportPercent.text = "$value%"
        }
        model.exportNotice.observe(viewLifecycleOwner) { notice ->
            if (notice == null || !isAdded) return@observe
            model.consumeNotice()
            val nav = findNavController()
            if (notice.uri != null && nav.currentDestination?.id == R.id.VideoExportFragment) {
                val args = Bundle().apply {
                    putString("resultUri", notice.uri)
                    putString("mediaType", "VIDEO")
                    putString("title", "Your Blurred Video")
                }
                nav.navigate(R.id.action_VideoExportFragment_to_ExportResultFragment, args)
            } else if (notice.error != null && nav.currentDestination?.id == R.id.VideoExportFragment) {
                binding.videoExportStatus.text = "Export failed"
                binding.videoExportButton.isEnabled = true
                binding.videoExportButton.alpha = 1f
                binding.videoExportButton.text = "Try Export Again"
                android.widget.Toast.makeText(requireContext(), notice.error, android.widget.Toast.LENGTH_LONG).show()
            }
        }

        val session = model.session
        binding.videoExportFrameRate.text = "${session.videoFrameRate.coerceIn(24, 60)} fps"
        viewLifecycleOwner.lifecycleScope.launch {
            val info = withContext(Dispatchers.IO) {
                runCatching { VideoFrames.info(requireContext().applicationContext, Uri.parse(session.uri)) }.getOrNull()
            }
            if (_binding == null) return@launch
            sourceInfo = info
            if (info == null) {
                binding.videoExportEstimate.text = "Video details unavailable"
                binding.videoExportButton.isEnabled = false
                return@launch
            }
            val maxSourceSide = maxOf(info.width, info.height)
            supportedResolutions = buildSet {
                add("720p")
                if (maxSourceSide >= 1920) add("1080p")
                if (maxSourceSide >= 3840 && Runtime.getRuntime().maxMemory() >= 768L * 1024L * 1024L) add("4K")
            }
            binding.videoResolution4k.visibility = if ("4K" in supportedResolutions) View.VISIBLE else View.GONE
            val chosen = session.videoResolution.takeIf { it in supportedResolutions }
                ?: if ("1080p" in supportedResolutions) "1080p" else "720p"
            if (chosen != session.videoResolution) model.update(model.session.copy(videoResolution = chosen))
            renderResolutionSelection(chosen)
            updateEstimate()
        }
    }

    private fun chooseResolution(resolution: String) {
        if (resolution !in supportedResolutions) return
        model.update(model.session.copy(videoResolution = resolution))
        renderResolutionSelection(resolution)
        updateEstimate()
    }

    private fun renderResolutionSelection(selected: String) {
        listOf(
            "720p" to binding.videoResolution720,
            "1080p" to binding.videoResolution1080,
            "4K" to binding.videoResolution4k
        ).forEach { (name, card) ->
            val active = name == selected
            card.setBackgroundResource(if (active) R.drawable.video_resolution_selected else R.drawable.video_resolution_unselected)
            card.alpha = if (name in supportedResolutions) 1f else 0.45f
            card.isEnabled = name in supportedResolutions
            (card.getChildAt(0) as? android.widget.TextView)?.setTextColor(android.graphics.Color.parseColor(if (active) "#842CFF" else "#7B7A7A"))
            (card.getChildAt(1) as? android.widget.TextView)?.setTextColor(android.graphics.Color.parseColor(if (active) "#842CFF" else "#7B7A7A"))
        }
    }

    private fun updateEstimate() {
        val info = sourceInfo ?: return
        val maxSide = when (model.session.videoResolution) {
            "720p" -> 1280f
            "4K" -> 3840f
            else -> 1920f
        }
        val scale = maxSide / maxOf(info.width, info.height).coerceAtLeast(1)
        val width = ((info.width * scale).toInt().coerceAtLeast(2) and -2)
        val height = ((info.height * scale).toInt().coerceAtLeast(2) and -2)
        val videoBitrate = (width.toLong() * height * 5L).coerceIn(2_000_000L, 40_000_000L)
        val bytes = info.durationUs.coerceAtLeast(0L) / 1_000_000.0 * (videoBitrate + 128_000L) / 8.0
        binding.videoExportEstimate.text = "Estimated Size: ~${formatBytes(bytes)}"
    }

    private fun formatBytes(bytes: Double): String = when {
        bytes >= 1_000_000_000 -> String.format(Locale.US, "%.1f GB", bytes / 1_000_000_000)
        bytes >= 1_000_000 -> String.format(Locale.US, "%.0f MB", bytes / 1_000_000)
        else -> String.format(Locale.US, "%.0f KB", bytes / 1_000)
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
