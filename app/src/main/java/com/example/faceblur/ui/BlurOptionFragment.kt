package com.example.faceblur.ui

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.graphics.drawable.GradientDrawable
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.navigation.navGraphViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.faceblur.R
import com.example.faceblur.core.PreviewMedia
import com.example.faceblur.core.SessionRenderer
import com.example.faceblur.databinding.FragmentBlurOptionBinding
import com.example.faceblur.databinding.ItemManualSelectionBinding
import com.example.faceblur.model.EditRegion
import com.example.faceblur.model.MediaType
import com.example.faceblur.ui.widget.RegionOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class BlurOptionFragment : Fragment() {
    private var _binding: FragmentBlurOptionBinding? = null
    private val binding get() = _binding!!
    private val model: EditSessionViewModel by navGraphViewModels(R.id.nav_graph)
    private var source: Bitmap? = null
    private var previewJob: Job? = null
    private var videoProgressDialog: AlertDialog? = null
    private val imageSheet get() = childFragmentManager.findFragmentByTag("imageExport") as? ImageExportSheet
    private var pendingFormat = "JPEG"
    private var paletteExpanded = false

    private lateinit var overlay: RegionOverlay
    private val thumbCache = object : android.util.LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val thumbnails = Thumbnails()
    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()
    private val thumbSemaphore = Semaphore(2)

    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            if (model.session.type == MediaType.VIDEO) model.exportVideo(requireContext())
            else model.exportImage(requireContext(), pendingFormat)
        } else if (imageSheet != null) {
            imageSheet?.showError("Storage permission is required to save")
        } else {
            _binding?.let { android.widget.Toast.makeText(context, "Storage permission is required to save", android.widget.Toast.LENGTH_SHORT).show() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingFormat = savedInstanceState?.getString("format") ?: "JPEG"
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("format", pendingFormat)
        outState.putBoolean("paletteExpanded", paletteExpanded)
        super.onSaveInstanceState(outState)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentBlurOptionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        var s = model.session
        paletteExpanded = savedInstanceState?.getBoolean("paletteExpanded")
            ?: (s.effect == "COLOR_TINT")
        val paletteColors = intArrayOf(
            Color.BLACK, Color.rgb(41, 58, 244), Color.rgb(36, 242, 80),
            Color.rgb(184, 193, 25), Color.rgb(244, 94, 234), Color.rgb(94, 229, 244),
            Color.rgb(180, 17, 158), Color.rgb(87, 117, 32), Color.rgb(198, 76, 76),
            Color.rgb(70, 131, 200), Color.rgb(249, 183, 139), Color.rgb(180, 85, 214)
        )
        if (s.effect == "COLOR_TINT" && s.color != Color.TRANSPARENT && s.color !in paletteColors) {
            s = s.copy(color = Color.BLACK)
            model.update(s)
        }
        val rawTitle = if (s.type == MediaType.VIDEO) "Video Blur Editor" else "Image Blur Editor"
        binding.tvTitle.text = SpannableString(rawTitle).apply {
            setSpan(ForegroundColorSpan(Color.rgb(132, 44, 255)), rawTitle.indexOf("Editor"), length, 0)
        }
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // The activity already applies the status bar inset.
            binding.header.updatePadding(top = maxOf(dp(8), dp(64) - bars.top))
            binding.footer.updatePadding(bottom = bars.bottom + dp(12))
            insets
        }
        ViewCompat.requestApplyInsets(view)
        view.addOnLayoutChangeListener { _, left, _, right, bottom, oldLeft, _, oldRight, oldBottom ->
            if (right - left != oldRight - oldLeft || bottom != oldBottom) sizePreview()
        }
        setupThumbnails()
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }

        binding.btnExportIcon.setOnClickListener { openExportFlow() }

        // Set up RegionOverlay inside overlay_container
        overlay = RegionOverlay(requireContext())
        binding.overlayContainer.addView(overlay, ViewGroup.LayoutParams(-1, -1))
        overlay.targetImageView = binding.imgBlurPreview
        overlay.previewSelections = true

        fun showEffect(effect: String) = with(binding) {
            val purple = Color.rgb(132, 44, 255)
            val gray = Color.rgb(154, 154, 154)
            val selected = BlurEffectSelection(effect)
            btnTypeGaussian.isSelected = selected.gaussian
            btnTypeMosaic.isSelected = selected.mosaic
            btnTypeColour.isSelected = selected.colour
            btnOptBackground.isSelected = selected.backgroundBlur
            tvTypeGaussian.setTextColor(if (btnTypeGaussian.isSelected) purple else gray)
            tvTypeMosaic.setTextColor(if (btnTypeMosaic.isSelected) purple else gray)
            tvTypeColour.setTextColor(if (btnTypeColour.isSelected) purple else gray)
            val gaussianColor = if (btnTypeGaussian.isSelected) purple else gray
            val mosaicColor = if (btnTypeMosaic.isSelected) purple else gray
            val colourColor = if (btnTypeColour.isSelected) purple else gray
            imgTypeGaussian.setColorFilter(gaussianColor)
            imgTypeMosaic.setColorFilter(mosaicColor)
            imgTypeColour.setColorFilter(colourColor)
            btnOptColor.visibility = if (btnTypeColour.isSelected) View.VISIBLE else View.GONE
            paletteRow.visibility = if (btnTypeColour.isSelected && paletteExpanded) View.VISIBLE else View.GONE
            cardBlurToolbar.updateLayoutParams<LinearLayout.LayoutParams> {
                topMargin = dp(if (btnTypeColour.isSelected && paletteExpanded) 11 else 21)
            }
            btnOptBackground.setTextColor(if (btnOptBackground.isSelected) purple else Color.rgb(124, 124, 124))
        }

        fun chooseEffect(effect: String) {
            model.update(model.session.copy(effect = effect))
            showEffect(effect)
            render()
        }
        showEffect(s.effect)

        fun renderPaletteSelection() {
            binding.paletteSwatches.removeAllViews()
            paletteColors.forEachIndexed { index, color ->
                val selected = model.session.color == color
                val outer = FrameLayout(requireContext()).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(36), dp(36)).apply {
                        if (index > 0) marginStart = dp(14)
                    }
                    isClickable = true
                    isFocusable = true
                    isSelected = selected
                    contentDescription = "${if (selected) "Selected, " else ""}colour ${index + 1}"
                    setOnClickListener {
                        this@BlurOptionFragment.overlay.samplingColor = false
                        paletteExpanded = true
                        model.update(model.session.copy(color = color, effect = "COLOR_TINT"))
                        showEffect("COLOR_TINT")
                        renderPaletteSelection()
                        render()
                    }
                }
                val inset = if (selected) dp(2) else 0
                if (selected) outer.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.rgb(132, 44, 255))
                }
                outer.addView(View(requireContext()).apply {
                    layoutParams = FrameLayout.LayoutParams(dp(36) - inset * 2, dp(36) - inset * 2, android.view.Gravity.CENTER)
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(color)
                    }
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                })
                binding.paletteSwatches.addView(outer)
            }
        }
        renderPaletteSelection()
        binding.btnTypeGaussian.setOnClickListener { chooseEffect("GAUSSIAN") }
        binding.btnTypeMosaic.setOnClickListener { chooseEffect("MOSAIC") }
        binding.btnTypeColour.setOnClickListener {
            paletteExpanded = true
            if (model.session.color != Color.TRANSPARENT && model.session.color !in paletteColors) {
                model.update(model.session.copy(color = Color.BLACK))
            }
            chooseEffect("COLOR_TINT")
            renderPaletteSelection()
            binding.contentScroll.post { binding.contentScroll.smoothScrollTo(0, binding.paletteRow.top) }
        }
        binding.btnOptBackground.setOnClickListener {
            chooseEffect(if (model.session.effect == "BACKGROUND_BLUR") "GAUSSIAN" else "BACKGROUND_BLUR")
        }

        val intensity = s.intensity.coerceIn(1, 100)
        binding.seekbarIntensity.progress = (intensity - 1).coerceIn(0, 99)
        binding.tvIntensityLabel.text = "${intensity}%"

        binding.seekbarIntensity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                val value = progress + 1
                model.update(model.session.copy(intensity = value))
                binding.tvIntensityLabel.text = "${value}%"
                render()
            }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })

        binding.btnReset.setOnClickListener {
            val defaultIntensity = if (model.session.type == MediaType.IMAGE) 60 else 25
            binding.seekbarIntensity.progress = defaultIntensity - 1
        }

        fun showShape(shape: String) {
            binding.btnOptShape.text = if (shape == "OVAL") "Shape (Oval)" else "Shape (Rectangle)"
            overlay.rectangularMask = shape == "RECTANGLE"
            overlay.invalidate()
        }
        showShape(s.shape)
        binding.btnOptShape.setOnClickListener {
            val next = if (model.session.shape == "OVAL") "RECTANGLE" else "OVAL"
            model.update(model.session.copy(shape = next))
            showShape(next)
            render()
        }

        binding.btnOptColor.setOnClickListener {
            paletteExpanded = !paletteExpanded
            if (model.session.effect != "COLOR_TINT") {
                val colour = if (model.session.color == Color.TRANSPARENT || model.session.color in paletteColors) model.session.color else Color.BLACK
                model.update(model.session.copy(effect = "COLOR_TINT", color = colour))
                renderPaletteSelection()
            }
            showEffect("COLOR_TINT")
            if (paletteExpanded) binding.contentScroll.post {
                binding.contentScroll.smoothScrollTo(0, binding.paletteRow.top)
            }
        }

        binding.btnPaletteNone.setOnClickListener {
            overlay.samplingColor = false
            model.update(model.session.copy(color = Color.TRANSPARENT, effect = "COLOR_TINT"))
            paletteExpanded = true
            showEffect("COLOR_TINT")
            renderPaletteSelection()
            render()
        }
        binding.btnPaletteEyedropper.setOnClickListener {
            paletteExpanded = true
            showEffect("COLOR_TINT")
            overlay.samplingColor = true
            android.widget.Toast.makeText(context, "Tap a colour in the image", android.widget.Toast.LENGTH_SHORT).show()
        }
        overlay.onSampleColor = { x, y ->
            source?.let { bitmap ->
                val sampleX = (x * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
                val sampleY = (y * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
                val pixel = bitmap.getPixel(sampleX, sampleY)
                model.update(model.session.copy(color = Color.rgb(Color.red(pixel), Color.green(pixel), Color.blue(pixel)), effect = "COLOR_TINT"))
                overlay.samplingColor = false
                paletteExpanded = true
                showEffect("COLOR_TINT")
                renderPaletteSelection()
                render()
            }
        }

        // Clear All
        binding.btnClearAll.setOnClickListener {
            model.update(model.session.copy(selected = emptySet(), manual = emptyList()))
            refreshThumbnails()
            render()
        }

        binding.btnExportSave.isEnabled = false
        val app = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            source = withContext(Dispatchers.IO) {
                runCatching { PreviewMedia.load(app, Uri.parse(s.uri), s.type) }.getOrNull()
            }
            if (source == null) {
                android.widget.Toast.makeText(context, "Media unavailable", android.widget.Toast.LENGTH_SHORT).show()
                return@launch
            }
            binding.imgBlurPreview.setImageBitmap(source)
            sizePreview()
            binding.btnExportSave.isEnabled = model.session.status != "EXPORTING" && model.session.status != "COMMITTING"
            refreshThumbnails()
            render()
        }

        // Export & Save button
        binding.btnExportSave.setOnClickListener { openExportFlow() }

        childFragmentManager.setFragmentResultListener("imageExport", viewLifecycleOwner) { _, bundle ->
            pendingFormat = bundle.getString("format") ?: "JPEG"
            if (Build.VERSION.SDK_INT <= 28 && ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                model.exportImage(requireContext(), pendingFormat)
            }
        }

        model.progress.observe(viewLifecycleOwner) { progress ->
            val video = model.session.type == MediaType.VIDEO
            binding.tvExportText.text = if (!video || progress == null) "Export & Save" else
                progress + if (video && model.session.status == "EXPORTING") " · Cancel" else ""
            binding.btnExportSave.isEnabled = source != null &&
                (progress == null || (video && model.session.status == "EXPORTING"))
            if (video) {
                updateVideoProgress(progress)
            } else {
                imageSheet?.setSaving(progress != null)
            }
        }

        model.exportNotice.observe(viewLifecycleOwner) { notice ->
            if (notice != null) {
                model.consumeNotice()
                notice.warning?.let { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show() }
                if (notice.uri != null) {
                    imageSheet?.dismiss()
                    findNavController().navigate(R.id.action_BlurOptionFragment_to_ExportResultFragment, Bundle().apply {
                        putString("resultUri", notice.uri)
                        putString("mediaType", model.session.type.name)
                    })
                } else if (imageSheet != null) {
                    imageSheet?.showError(notice.error ?: "Export failed")
                } else {
                    AlertDialog.Builder(requireContext())
                        .setMessage(notice.error ?: "Export failed")
                        .setPositiveButton("OK", null)
                        .show()
                }
            }
        }

        refreshThumbnails()
    }

    private fun openExportFlow() {
        if (model.session.status == "EXPORTING" && model.session.type == MediaType.VIDEO) {
            AlertDialog.Builder(requireContext())
                .setMessage("Cancel video processing?")
                .setNegativeButton("Continue", null)
                .setPositiveButton("Cancel export") { _, _ -> model.cancelVideoExport() }
                .show()
        } else if (model.session.type == MediaType.IMAGE) {
            if (imageSheet == null && !childFragmentManager.isStateSaved && model.session.status != "EXPORTING") {
                ImageExportSheet().apply {
                    arguments = Bundle().apply { putString("format", model.session.format) }
                }.showNow(childFragmentManager, "imageExport")
            }
        } else {
            showVideoExport()
        }
    }

    private fun sizePreview() {
        val image = source ?: return
        val width = binding.root.width - dp(32)
        if (width <= 0) return
        val heightLimit = maxOf(dp(220).toFloat(), binding.root.height * 0.65f)
        val scale = minOf(width.toFloat() / image.width, heightLimit / image.height)
        binding.cardCanvas.updateLayoutParams {
            this.width = (image.width * scale).roundToInt().coerceAtLeast(1)
            height = (image.height * scale).roundToInt().coerceAtLeast(1)
        }
        overlay.invalidate()
    }

    private fun setupThumbnails() = with(binding.selectedThumbnails) {
        adapter = thumbnails
        itemAnimator = null
        addOnLayoutChangeListener { _, l, _, r, _, oldL, _, oldR, _ ->
            if (r - l != oldR - oldL) {
                val slots = ((width + dp(8)) / dp(72)).coerceAtLeast(1)
                thumbnails.gap = if (slots > 1) (width - slots * dp(64)) / (slots - 1) else 0
                post { if (adapter === thumbnails) thumbnails.notifyDataSetChanged() }
            }
        }
        addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(rv: RecyclerView, newState: Int) {
                if (newState != RecyclerView.SCROLL_STATE_IDLE || !rv.canScrollHorizontally(1)) return
                val manager = rv.layoutManager as LinearLayoutManager
                val first = manager.findFirstVisibleItemPosition()
                val offset = manager.findViewByPosition(first)?.left ?: return
                if (offset < 0) {
                    val step = dp(64) + thumbnails.gap
                    rv.smoothScrollBy(if (-offset > step / 2) offset + step else offset, 0)
                }
            }
        })
    }

    private fun refreshThumbnails() {
        val session = model.session
        val faces = session.faces.filter { it.id in session.selected }
        val strokes = session.manual.groupBy { it.id.substringBefore(':') }
        // A tracked video face can first appear much later than the preview frame.
        overlay.faces = if (session.type == MediaType.VIDEO) session.faces.filter { it.timeUs == 0L } else session.faces
        overlay.selected = session.selected
        overlay.brushStrokes = strokes.values.toList()
        overlay.rectangularMask = session.shape == "RECTANGLE"
        overlay.invalidate()

        val crops = strokes.values.map { marks ->
            marks.first().copy(left = marks.minOf { it.left }, top = marks.minOf { it.top },
                right = marks.maxOf { it.right }, bottom = marks.maxOf { it.bottom })
        }
        binding.tvSelectedCount.text = "Selected Faces(${faces.size + crops.size})"
        binding.btnClearAll.isEnabled = faces.isNotEmpty() || crops.isNotEmpty()
        binding.selectedThumbnails.visibility = if (binding.btnClearAll.isEnabled) View.VISIBLE else View.INVISIBLE
        if (source != null) {
            thumbnails.items = faces + crops
            thumbnails.notifyDataSetChanged()
        }
    }

    private fun remove(region: EditRegion) {
        val session = model.session
        if (region.id in session.selected) {
            model.update(session.copy(selected = session.selected - region.id))
        } else {
            val stroke = region.id.substringBefore(':')
            model.update(session.copy(manual = session.manual.filterNot { it.id.substringBefore(':') == stroke }))
        }
        refreshThumbnails()
        render()
    }

    private class Thumbnail(val item: ItemManualSelectionBinding) : RecyclerView.ViewHolder(item.root) {
        var job: Job? = null
    }

    private inner class Thumbnails : RecyclerView.Adapter<Thumbnail>() {
        var items: List<EditRegion> = emptyList()
        var gap = 0

        override fun getItemCount() = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Thumbnail(ItemManualSelectionBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Thumbnail, position: Int) {
            val region = items[position]
            val image = holder.item.crop
            holder.itemView.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                marginEnd = if (position == items.lastIndex) 0 else gap
            }
            holder.itemView.contentDescription = "Remove selection ${position + 1}"
            holder.itemView.setOnClickListener { remove(region) }
            holder.job?.cancel()
            val cached = thumbCache.get(region.id)
            image.setImageBitmap(cached)
            if (cached != null) return
            val context = image.context.applicationContext
            val session = model.session
            val bitmap = source ?: return
            val side = dp(64)
            holder.job = viewLifecycleOwner.lifecycleScope.launch {
                val crop = withContext(Dispatchers.IO) {
                    thumbSemaphore.withPermit {
                        runCatching {
                            val frame = if (session.type == MediaType.VIDEO && region.timeUs != 0L) {
                                PreviewMedia.load(context, Uri.parse(session.uri), session.type, region.timeUs)
                            } else bitmap
                            val x = (region.left * frame.width).toInt().coerceIn(0, frame.width - 1)
                            val y = (region.top * frame.height).toInt().coerceIn(0, frame.height - 1)
                            val w = ((region.right * frame.width).roundToInt() - x).coerceIn(1, frame.width - x)
                            val h = ((region.bottom * frame.height).roundToInt() - y).coerceIn(1, frame.height - y)
                            val part = Bitmap.createBitmap(frame, x, y, w, h)
                            android.media.ThumbnailUtils.extractThumbnail(part, side, side)
                        }.getOrNull()
                    }
                }
                if (crop != null) {
                    thumbCache.put(region.id, crop)
                    image.setImageBitmap(crop)
                }
            }
        }

        override fun onViewRecycled(holder: Thumbnail) {
            holder.job?.cancel()
            holder.item.crop.setImageDrawable(null)
        }
    }

    private fun showVideoExport() {
        val session = model.session
        AlertDialog.Builder(requireContext())
            .setTitle("Video export settings")
            .setMessage("Resolution: original (${session.width} × ${session.height})\nFrame rate: source timestamps\nFormat: MP4 (H.264)\n\nExport Blurred Video")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Export & Process") { _, _ ->
                if (Build.VERSION.SDK_INT <= 28 && ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                    permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                } else {
                    model.exportVideo(requireContext())
                }
            }.show()
    }

    private fun updateVideoProgress(progress: String?) {
        if (progress == null) {
            videoProgressDialog?.dismiss()
            videoProgressDialog = null
            return
        }
        val dialog = videoProgressDialog ?: run {
            val content = layoutInflater.inflate(R.layout.dialog_video_progress, null)
            val created = AlertDialog.Builder(requireContext()).setView(content).setCancelable(false).create()
            content.findViewById<View>(R.id.cancel_video).setOnClickListener {
                model.cancelVideoExport()
            }
            videoProgressDialog = created
            created.show()
            created
        }
        val match = Regex("""Processing frame (\d+) / (\d+)""").find(progress)
        val percent = match?.let {
            val current = it.groupValues[1].toLongOrNull() ?: 0
            val total = it.groupValues[2].toLongOrNull() ?: 0
            if (total > 0) (current * 100 / total).coerceIn(0, 100).toInt() else null
        }
        dialog.findViewById<android.widget.TextView>(R.id.video_percent)?.text = percent?.let { "$it%" } ?: "…"
        dialog.findViewById<android.widget.TextView>(R.id.video_progress_label)?.text = progress
        dialog.findViewById<View>(R.id.cancel_video)?.isEnabled = model.session.status == "EXPORTING"
        if (percent != null) {
            dialog.findViewById<com.google.android.material.progressindicator.CircularProgressIndicator>(R.id.video_progress)
                ?.setProgressCompat(percent, true)
        }
    }

    private fun render() {
        val bitmap = source ?: return
        val current = model.session
        val snapshot = if (current.type == MediaType.VIDEO) {
            current.copy(faces = current.faces.filter { it.timeUs == 0L })
        } else current

        previewJob?.cancel()
        view ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            delay(80)
            val out = withContext(Dispatchers.Default) {
                runCatching { SessionRenderer.render(bitmap, snapshot) }.getOrNull()
            }
            if (out != null) {
                _binding?.imgBlurPreview?.setImageBitmap(out)
            }
        }.also { previewJob = it }
    }

    override fun onDestroyView() {
        binding.selectedThumbnails.adapter = null
        thumbnails.items = emptyList()
        thumbCache.evictAll()
        overlay.targetImageView = null
        overlay.samplingColor = false
        overlay.onSampleColor = null
        videoProgressDialog?.dismiss()
        videoProgressDialog = null
        previewJob?.cancel()
        binding.imgBlurPreview.setImageDrawable(null)
        source = null
        _binding = null
        super.onDestroyView()
    }
}
