package com.example.faceblur.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.navigation.navGraphViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.faceblur.R
import com.example.faceblur.core.PreviewMedia
import com.example.faceblur.core.SessionRenderer
import com.example.faceblur.core.VideoAnalysisTimeline
import com.example.faceblur.databinding.FragmentVideoBlurEditorBinding
import com.example.faceblur.databinding.ItemVideoEditorFaceBinding
import com.example.faceblur.model.EditRegion
import com.example.faceblur.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Video-only editor state; image editing continues to use BlurOptionFragment. */
class VideoBlurEditorFragment : Fragment() {
    private var _binding: FragmentVideoBlurEditorBinding? = null
    private val binding get() = _binding!!
    private val model: EditSessionViewModel by navGraphViewModels(R.id.nav_graph)
    private val thumbCache = object : android.util.LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val thumbSemaphore = Semaphore(2)
    private lateinit var facesAdapter: FaceChips
    private var previewJob: Job? = null
    private var previewBitmap: Bitmap? = null
    private var previewGeneration = 0
    private val paletteColors = intArrayOf(
        Color.BLACK, Color.rgb(41, 58, 244), Color.rgb(36, 242, 80), Color.rgb(184, 193, 25),
        Color.rgb(244, 94, 234), Color.rgb(94, 229, 244), Color.rgb(180, 17, 158),
        Color.rgb(87, 117, 32), Color.rgb(198, 76, 76), Color.rgb(70, 131, 200),
        Color.rgb(249, 183, 139), Color.rgb(180, 85, 214)
    )

    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentVideoBlurEditorBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.videoEditorTitle.text = SpannableString("Video Blur Editor").apply {
            setSpan(ForegroundColorSpan(Color.parseColor("#842CFF")), 11, length, 0)
        }
        facesAdapter = FaceChips()
        binding.videoEditorFaceThumbnails.layoutManager = LinearLayoutManager(requireContext(), RecyclerView.HORIZONTAL, false)
        binding.videoEditorFaceThumbnails.adapter = facesAdapter
        binding.videoEditorBack.setOnClickListener { findNavController().navigateUp() }
        binding.videoEditorContinue.setOnClickListener {
            if (model.session.selected.isEmpty() && !model.session.blurEntireVideo) {
                Toast.makeText(requireContext(), "Select at least one face to blur", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            findNavController().navigate(R.id.action_VideoBlurEditorFragment_to_VideoExportFragment)
        }
        binding.videoEffectGaussian.setOnClickListener { chooseEffect("GAUSSIAN") }
        binding.videoEffectMosaic.setOnClickListener { chooseEffect("MOSAIC") }
        binding.videoEffectColour.setOnClickListener { chooseEffect("COLOR_TINT") }
        binding.videoShapeAuto.setOnClickListener { chooseShape("AUTO") }
        binding.videoShapeCircle.setOnClickListener { chooseShape("CIRCLE") }
        binding.videoShapeRectangle.setOnClickListener { chooseShape("RECTANGLE") }
        binding.videoBlurEntireSwitch.isChecked = model.session.blurEntireVideo
        binding.videoBlurEntireSwitch.setOnCheckedChangeListener { _, checked ->
            model.update(model.session.copy(blurEntireVideo = checked))
            refreshPreview()
        }

        val session = model.session
        binding.videoPrimarySeek.progress = (session.intensity.coerceIn(1, 100) - 1).coerceIn(0, 99)
        binding.videoPrimarySeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val value = progress + 1
                model.update(model.session.copy(intensity = value))
                binding.videoPrimaryValue.text = "$value%"
            }
            override fun onStartTrackingTouch(bar: SeekBar?) = Unit
            override fun onStopTrackingTouch(bar: SeekBar?) { refreshPreview() }
        })
        binding.videoFeatherSeek.progress = session.videoFeather.coerceIn(0, 100) * 99 / 100
        binding.videoFeatherSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val value = (progress * 100 / 99).coerceIn(0, 100)
                model.update(model.session.copy(videoFeather = value))
                binding.videoFeatherValue.text = "$value%"
            }
            override fun onStartTrackingTouch(bar: SeekBar?) = Unit
            override fun onStopTrackingTouch(bar: SeekBar?) { refreshPreview() }
        })
        showShape(session.videoShape)
        showEffect(session.effect)
        renderPalette()
        refreshFaces()
        refreshPreview()
    }

    private fun chooseEffect(effect: String) {
        val session = model.session
        model.update(session.copy(effect = effect, color = if (effect == "COLOR_TINT" && session.color == Color.TRANSPARENT) Color.BLACK else session.color))
        showEffect(effect)
        renderPalette()
        refreshPreview()
    }

    private fun showEffect(effect: String) {
        val selected = when (effect) {
            "MOSAIC" -> R.id.video_effect_mosaic
            "COLOR_TINT" -> R.id.video_effect_colour
            else -> R.id.video_effect_gaussian
        }
        val controls = listOf(
            R.id.video_effect_gaussian to R.id.video_effect_gaussian_label,
            R.id.video_effect_mosaic to R.id.video_effect_mosaic_label,
            R.id.video_effect_colour to R.id.video_effect_colour_label
        )
        controls.forEach { (containerId, labelId) ->
            val active = containerId == selected
            binding.root.findViewById<View>(containerId).setBackgroundResource(
                if (active) R.drawable.video_effect_card_selected else R.drawable.video_effect_card
            )
            binding.root.findViewById<TextView>(labelId).setTextColor(
                Color.parseColor(if (active) "#842CFF" else "#9A9A9A")
            )
        }
        listOf(
            R.id.video_effect_gaussian_icon to (selected == R.id.video_effect_gaussian),
            R.id.video_effect_mosaic_icon to (selected == R.id.video_effect_mosaic),
            R.id.video_effect_colour_icon to (selected == R.id.video_effect_colour)
        ).forEach { (iconId, active) ->
            binding.root.findViewById<ImageView>(iconId).imageTintList =
                android.content.res.ColorStateList.valueOf(
                    Color.parseColor(if (active) "#842CFF" else "#9A9A9A")
                )
        }
        val colour = effect == "COLOR_TINT"
        binding.videoPrimaryLabel.text = if (colour) "Opacity" else "Intensity"
        binding.videoFeatherGroup.visibility = if (colour) View.GONE else View.VISIBLE
        binding.videoFeatherDivider.visibility = if (colour) View.GONE else View.VISIBLE
        binding.videoPrimaryValue.text = "${model.session.intensity}%"
        binding.videoFeatherValue.text = "${model.session.videoFeather}%"
        binding.videoPaletteScroll.visibility = if (colour) View.VISIBLE else View.GONE
    }

    private fun chooseShape(shape: String) {
        model.update(model.session.copy(videoShape = shape))
        showShape(shape)
        refreshPreview()
    }

    private fun showShape(shape: String) {
        val options = listOf(
            Triple("AUTO", binding.videoShapeAuto, R.id.video_shape_auto_label),
            Triple("CIRCLE", binding.videoShapeCircle, R.id.video_shape_circle_label),
            Triple("RECTANGLE", binding.videoShapeRectangle, R.id.video_shape_rectangle_label)
        )
        options.forEach { (name, view, labelId) ->
            val active = name == shape
            view.setBackgroundResource(if (active) R.drawable.video_shape_selected else R.drawable.video_shape_unselected)
            view.findViewById<TextView>(labelId).apply {
                setTextColor(Color.parseColor(if (active) "#842CFF" else "#696969"))
                typeface = ResourcesCompat.getFont(
                    requireContext(),
                    if (active) R.font.visby_round_demibold else R.font.visby_round_medium
                )
            }
            val iconId = when (name) {
                "AUTO" -> R.id.video_shape_auto_icon
                "CIRCLE" -> R.id.video_shape_circle_icon
                else -> R.id.video_shape_rectangle_icon
            }
            view.findViewById<ImageView>(iconId).imageTintList =
                android.content.res.ColorStateList.valueOf(
                    Color.parseColor(if (active) "#842CFF" else "#929292")
                )
        }
    }

    private fun renderPalette() {
        binding.videoPaletteSwatches.removeAllViews()
        paletteColors.forEachIndexed { index, colour ->
            val chosen = model.session.color == colour
            val swatch = View(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                    if (index > 0) marginStart = dp(14)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(colour)
                    if (chosen) setStroke(dp(2), Color.parseColor("#842CFF"))
                }
                contentDescription = if (chosen) "Selected colour" else "Colour option"
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    model.update(model.session.copy(effect = "COLOR_TINT", color = colour))
                    showEffect("COLOR_TINT")
                    renderPalette()
                    refreshPreview()
                }
            }
            binding.videoPaletteSwatches.addView(swatch)
        }
    }

    private fun refreshFaces() {
        val session = model.session
        val selected = session.faces.filter { it.id in session.selected }
        binding.videoEditorSelectedCount.text = if (selected.size == 1) "1 face selected" else "${selected.size} faces selected"
        facesAdapter.items = selected
        facesAdapter.notifyDataSetChanged()
    }

    /** Render a real frame from the selected clip with the current track/effect settings. */
    private fun refreshPreview() {
        if (_binding == null || model.session.uri.isBlank()) return
        previewJob?.cancel()
        val generation = ++previewGeneration
        val context = requireContext().applicationContext
        val snapshot = model.session
        val previewTime = snapshot.faces.firstOrNull { it.id in snapshot.selected }?.timeUs ?: 0L
        previewJob = viewLifecycleOwner.lifecycleScope.launch {
            kotlinx.coroutines.delay(100)
            var generated: Bitmap? = null
            try {
                val rendered = withContext(Dispatchers.IO) {
                    val source = PreviewMedia.load(context, Uri.parse(snapshot.uri), MediaType.VIDEO, previewTime, 960)
                    generated = source
                    val tracks = runCatching { VideoAnalysisTimeline.load(snapshot.analysisPath).regionsAt(previewTime) }
                        .getOrDefault(snapshot.faces)
                    val regions = if (snapshot.blurEntireVideo) {
                        listOf(EditRegion(id = "entire-video-preview", left = 0f, top = 0f, right = 1f, bottom = 1f))
                    } else tracks.filter { it.id in snapshot.selected } + snapshot.manual
                    val videoShape = if (snapshot.videoShape == "RECTANGLE") "RECTANGLE" else "OVAL"
                    val output = SessionRenderer.render(
                        source,
                        snapshot.copy(shape = videoShape),
                        regions
                    )
                    if (output !== source) source.recycle()
                    generated = output
                    output
                }
                if (_binding != null && generation == previewGeneration && !rendered.isRecycled) {
                    val old = previewBitmap
                    previewBitmap = rendered
                    binding.videoEditorPreviewImage.setImageBitmap(rendered)
                    if (old != null && old !== rendered && !old.isRecycled) old.recycle()
                    generated = null
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                generated?.let { if (!it.isRecycled) it.recycle() }
                throw cancelled
            } catch (_: Exception) {
                generated?.let { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    private inner class FaceChipHolder(val item: ItemVideoEditorFaceBinding) : RecyclerView.ViewHolder(item.root) {
        var job: Job? = null
    }

    private inner class FaceChips : RecyclerView.Adapter<FaceChipHolder>() {
        var items: List<EditRegion> = emptyList()
        override fun getItemCount() = items.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            FaceChipHolder(ItemVideoEditorFaceBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: FaceChipHolder, position: Int) {
            val region = items[position]
            holder.item.videoEditorFaceLabel.text = "Face ${position + 1}"
            holder.item.videoEditorFaceSelected.visibility = View.VISIBLE
            holder.item.root.setOnClickListener {
                val session = model.session
                val next = if (region.id in session.selected) session.selected - region.id else session.selected + region.id
                model.update(session.copy(selected = next))
                refreshFaces()
                refreshPreview()
            }
            holder.job?.cancel()
            val cached = thumbCache.get(region.id)
            holder.item.videoEditorFaceImage.setImageBitmap(cached)
            if (cached != null) return
            val context = requireContext().applicationContext
            val uri = Uri.parse(model.session.uri)
            holder.job = viewLifecycleOwner.lifecycleScope.launch {
                val crop = withContext(Dispatchers.IO) {
                    thumbSemaphore.withPermit {
                        runCatching {
                            val frame = PreviewMedia.load(context, uri, MediaType.VIDEO, region.timeUs)
                            val x = (region.left * frame.width).toInt().coerceIn(0, frame.width - 1)
                            val y = (region.top * frame.height).toInt().coerceIn(0, frame.height - 1)
                            val w = ((region.right * frame.width).roundToInt() - x).coerceIn(1, frame.width - x)
                            val h = ((region.bottom * frame.height).roundToInt() - y).coerceIn(1, frame.height - y)
                            val face = Bitmap.createBitmap(frame, x, y, w, h)
                            android.media.ThumbnailUtils.extractThumbnail(face, dp(53), dp(53))
                                .also { frame.recycle(); if (face !== frame) face.recycle() }
                        }.getOrNull()
                    }
                }
                if (crop != null && isAdded) {
                    thumbCache.put(region.id, crop)
                    holder.item.videoEditorFaceImage.setImageBitmap(crop)
                }
            }
        }

        override fun onViewRecycled(holder: FaceChipHolder) {
            holder.job?.cancel()
            holder.item.videoEditorFaceImage.setImageDrawable(null)
        }
    }

    override fun onDestroyView() {
        previewJob?.cancel()
        binding.videoEditorFaceThumbnails.adapter = null
        thumbCache.evictAll()
        previewBitmap?.let { if (!it.isRecycled) it.recycle() }
        previewBitmap = null
        _binding = null
        super.onDestroyView()
    }
}
