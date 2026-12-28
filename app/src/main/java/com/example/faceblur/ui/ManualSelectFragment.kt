package com.example.faceblur.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.SeekBar
import android.widget.Toast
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
import com.example.faceblur.databinding.FragmentManualSelectBinding
import com.example.faceblur.databinding.ItemManualSelectionBinding
import com.example.faceblur.model.EditRegion
import com.example.faceblur.model.MediaType
import com.example.faceblur.ui.widget.RegionOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class ManualSelectFragment : Fragment() {
    private var _binding: FragmentManualSelectBinding? = null
    private val binding get() = _binding!!
    private val model: EditSessionViewModel by navGraphViewModels(R.id.nav_graph)
    private lateinit var overlay: RegionOverlay
    private var previewBitmap: Bitmap? = null
    private val thumbnails = Thumbnails()
    private val thumbCache = object : android.util.LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val thumbSemaphore = Semaphore(2)
    private var brushControlState = BrushControlState()
    private fun dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentManualSelectBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.tvTitle.text = SpannableString("Manual Selection").apply {
            setSpan(ForegroundColorSpan(Color.rgb(132, 44, 255)), 7, length, 0)
        }
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            // MainActivity already offsets this fragment by the top system inset.
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.header.updatePadding(top = maxOf(dp(17), dp(67) - bars.top))
            binding.footer.updatePadding(bottom = bars.bottom + dp(12))
            insets
        }
        ViewCompat.requestApplyInsets(view)

        overlay = RegionOverlay(requireContext()).apply {
            targetImageView = binding.imgSelectPreview
            drawing = true
            onStrokeStart = {
                if (remainingMarks == 0) message("Selection limit reached. Remove a selection to keep drawing.")
            }
            onStrokeEnd = { marks ->
                if (marks.isNotEmpty()) {
                    // Keep unique mask IDs for the renderer. The common prefix lets a
                    // single drag be removed as a unit, even after session restoration.
                    val strokeId = marks.first().id
                    val stroke = marks.mapIndexed { index, mark -> mark.copy(id = "$strokeId:$index") }
                    val session = model.session
                    model.update(session.copy(manual = session.manual + stroke))
                    refreshUI()
                    binding.selectedThumbnails.scrollToPosition(thumbnails.itemCount - 1)
                }
            }
        }
        binding.overlayContainer.addView(overlay, ViewGroup.LayoutParams(-1, -1))
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnConfirmSelection.setOnClickListener {
            if (model.session.regions().isEmpty()) {
                message("Select a face or draw a region first")
            } else {
                findNavController().navigate(R.id.action_ManualSelectFragment_to_BlurOptionFragment)
            }
        }
        binding.btnClearAll.setOnClickListener {
            model.update(model.session.copy(selected = emptySet(), manual = emptyList()))
            refreshUI()
        }
        binding.btnToolMode.setOnClickListener {
            val session = model.session
            model.update(session.copy(selected = session.faces.map { it.id }.toSet()))
            refreshUI()
        }
        setupBrush(savedInstanceState)
        setupThumbnails()
        view.addOnLayoutChangeListener { _, wLeft, _, wRight, bottom, oldLeft, _, oldRight, oldBottom ->
            if (wRight - wLeft != oldRight - oldLeft || bottom != oldBottom) sizePreview()
        }

        val session = model.session
        val context = requireContext().applicationContext
        binding.btnConfirmSelection.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            val image = withContext(Dispatchers.IO) {
                runCatching { PreviewMedia.load(context, Uri.parse(session.uri), session.type) }.getOrNull()
            }
            if (image == null) {
                message("Couldn't open this media. Go back and choose it again.")
                return@launch
            }
            previewBitmap = image
            binding.imgSelectPreview.setImageBitmap(image)
            sizePreview()
            binding.btnConfirmSelection.isEnabled = true
            refreshUI()
        }
        refreshUI()
    }

    private fun sizePreview() {
        val image = previewBitmap ?: return
        val width = binding.root.width - dp(32)
        if (width <= 0) return
        val heightLimit = maxOf(dp(220).toFloat(), binding.root.height * 0.58f)
        val scale = minOf(width.toFloat() / image.width, heightLimit / image.height)
        binding.cardCanvas.updateLayoutParams {
            this.width = (image.width * scale).roundToInt().coerceAtLeast(1)
            height = (image.height * scale).roundToInt().coerceAtLeast(1)
        }
        overlay.invalidate()
    }

    private fun setupBrush(savedInstanceState: Bundle?) = with(binding) {
        brushControlState = BrushControlState(
            size = (savedInstanceState?.getInt("brushSize") ?: BrushControlState.DEFAULT_SIZE)
                .coerceIn(BrushControlState.MIN_SIZE, BrushControlState.MAX_SIZE),
            activeDirection = if (savedInstanceState?.getBoolean("brushIncreaseActive") != false)
                BrushDirection.INCREASE else BrushDirection.DECREASE
        )

        fun renderBrush() {
            val state = brushControlState
            overlay.brush = state.size
            tvBrushPercent.text = "${state.size}%"
            btnBrushPlus.isSelected = state.activeDirection == BrushDirection.INCREASE
            btnBrushMinus.isSelected = state.activeDirection == BrushDirection.DECREASE
            btnBrushPlus.setImageResource(if (btnBrushPlus.isSelected) R.drawable.manual_plus else R.drawable.manual_plus_inactive)
            btnBrushMinus.setImageResource(if (btnBrushMinus.isSelected) R.drawable.manual_minus_active else R.drawable.manual_minus)
            btnBrushPlus.isEnabled = state.size < BrushControlState.MAX_SIZE
            btnBrushMinus.isEnabled = state.size > BrushControlState.MIN_SIZE
            btnBrushPlus.alpha = if (btnBrushPlus.isEnabled) 1f else 0.45f
            btnBrushMinus.alpha = if (btnBrushMinus.isEnabled) 1f else 0.45f
            btnBrushPlus.contentDescription = if (btnBrushPlus.isSelected) "Increase brush size, active" else "Increase brush size"
            btnBrushMinus.contentDescription = if (btnBrushMinus.isSelected) "Decrease brush size, active" else "Decrease brush size"
        }

        seekbarBrush.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                brushControlState = brushControlState.moveSlider(progress + BrushControlState.MIN_SIZE)
                renderBrush()
            }
            override fun onStartTrackingTouch(bar: SeekBar?) = Unit
            override fun onStopTrackingTouch(bar: SeekBar?) = Unit
        })
        seekbarBrush.progress = brushControlState.size - BrushControlState.MIN_SIZE
        renderBrush()
        btnBrushPlus.setOnClickListener {
            brushControlState = brushControlState.adjust(BrushDirection.INCREASE)
            seekbarBrush.progress = brushControlState.size - BrushControlState.MIN_SIZE
            renderBrush()
        }
        btnBrushMinus.setOnClickListener {
            brushControlState = brushControlState.adjust(BrushDirection.DECREASE)
            seekbarBrush.progress = brushControlState.size - BrushControlState.MIN_SIZE
            renderBrush()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("brushSize", brushControlState.size)
        outState.putBoolean("brushIncreaseActive", brushControlState.activeDirection == BrushDirection.INCREASE)
        super.onSaveInstanceState(outState)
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

    private fun refreshUI() {
        val session = model.session
        val faces = session.faces.filter { it.id in session.selected }
        val strokes = session.manual.groupBy { it.id.substringBefore(':') }
        // A tracked video face can first appear much later than the preview frame.
        overlay.faces = if (session.type == MediaType.VIDEO) session.faces.filter { it.timeUs == 0L } else session.faces
        overlay.selected = session.selected
        overlay.brushStrokes = strokes.values.toList()
        overlay.rectangularMask = session.shape == "RECTANGLE"
        overlay.remainingMarks = (500 - session.manual.size).coerceAtLeast(0)
        overlay.invalidate()

        val crops = strokes.values.map { marks ->
            marks.first().copy(left = marks.minOf { it.left }, top = marks.minOf { it.top },
                right = marks.maxOf { it.right }, bottom = marks.maxOf { it.bottom })
        }
        binding.tvSelectedCount.text = "Selected Faces (${faces.size + crops.size})"
        binding.btnToolMode.isEnabled = faces.size < session.faces.size
        binding.btnClearAll.isEnabled = faces.isNotEmpty() || crops.isNotEmpty()
        if (previewBitmap != null) {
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
        refreshUI()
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
            val source = previewBitmap ?: return
            val side = dp(64)
            holder.job = viewLifecycleOwner.lifecycleScope.launch {
                val crop = withContext(Dispatchers.IO) {
                    thumbSemaphore.withPermit {
                        runCatching {
                            val frame = if (session.type == MediaType.VIDEO && region.timeUs != 0L) {
                                PreviewMedia.load(context, Uri.parse(session.uri), session.type, region.timeUs)
                            } else source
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

    private fun message(text: String) = Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show()

    override fun onDestroyView() {
        binding.selectedThumbnails.adapter = null
        thumbnails.items = emptyList()
        thumbCache.evictAll()
        overlay.targetImageView = null
        binding.imgSelectPreview.setImageDrawable(null)
        previewBitmap = null
        _binding = null
        super.onDestroyView()
    }
}
