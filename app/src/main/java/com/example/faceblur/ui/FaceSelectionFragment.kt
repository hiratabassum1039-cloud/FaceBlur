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
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.navigation.NavOptions
import androidx.navigation.navGraphViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.faceblur.R
import com.example.faceblur.core.PreviewMedia
import com.example.faceblur.core.VideoAnalysisTimeline
import com.example.faceblur.core.VideoTrackSummary
import com.example.faceblur.databinding.FragmentFaceSelectionBinding
import com.example.faceblur.model.EditRegion
import com.example.faceblur.model.MediaType
import com.example.faceblur.ui.widget.RegionOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.Locale

class FaceSelectionFragment : Fragment() {
    private var _binding: FragmentFaceSelectionBinding? = null
    private val binding get() = _binding!!
    private val model: EditSessionViewModel by navGraphViewModels(R.id.nav_graph)
    private lateinit var overlay: RegionOverlay
    private var previewBitmap: Bitmap? = null
    private var facesAdapter: FacesAdapter? = null
    private var videoFacesAdapter: VideoFacesAdapter? = null
    private val thumbCache = object : android.util.LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val thumbJobs = mutableListOf<Job>()
    private val thumbSemaphore = Semaphore(2)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentFaceSelectionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        if (model.session.type == MediaType.VIDEO) {
            binding.root.findViewById<View>(R.id.image_selection_content).visibility = View.GONE
            val videoContent = binding.root.findViewById<View>(R.id.video_selection_content)
            videoContent.visibility = View.VISIBLE
            setupVideoSelection(videoContent)
            return
        }
        binding.root.findViewById<View>(R.id.video_selection_content).visibility = View.GONE

        // Title styling: "Select Faces" with "Faces" in #842CFF
        val title = SpannableString("Select Faces")
        title.setSpan(ForegroundColorSpan(Color.parseColor("#842CFF")), 7, title.length, 0)
        binding.tvTitle.text = title

        // Set up RegionOverlay inside card_canvas overlay_container
        overlay = RegionOverlay(requireContext())
        binding.overlayContainer.addView(overlay, ViewGroup.LayoutParams(-1, -1))
        overlay.targetImageView = binding.imgPreview
        binding.imgPreview.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> overlay.invalidate() }

        overlay.onToggle = { id ->
            val s = model.session
            val nextSelected = if (id in s.selected) s.selected - id else s.selected + id
            model.update(s.copy(selected = nextSelected))
            refreshUI()
        }

        binding.btnBack.setOnClickListener { findNavController().navigateUp() }

        binding.btnManualSelect.setOnClickListener {
            findNavController().navigate(R.id.action_FaceSelectionFragment_to_ManualSelectFragment)
        }

        binding.btnContinue.setOnClickListener {
            findNavController().navigate(R.id.action_FaceSelectionFragment_to_BlurOptionFragment)
        }

        binding.btnSelectAll.setOnClickListener {
            val s = model.session
            val allIds = s.faces.map { it.id }.toSet()
            val allSelected = allIds.isNotEmpty() && s.selected.containsAll(allIds)
            val newSelected = if (allSelected) emptySet() else allIds
            model.update(s.copy(selected = newSelected))
            refreshUI()
        }

        binding.rvFaces.layoutManager = LinearLayoutManager(requireContext())

        // Load preview media bitmap
        val s = model.session
        val ctx = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                runCatching { PreviewMedia.load(ctx, Uri.parse(s.uri), s.type) }.getOrNull()
            }
            if (bitmap != null) {
                previewBitmap = bitmap
                binding.imgPreview.setImageBitmap(bitmap)
                binding.cardCanvas.post {
                    if (_binding == null) return@post
                    val width = binding.imgPreview.width
                    if (width > 0 && bitmap.width > 0 && bitmap.height > 0) {
                        val naturalHeight = (width.toFloat() * bitmap.height / bitmap.width).toInt()
                        val maxHeight = (width * 0.78f).toInt()
                        val params = binding.cardCanvas.layoutParams
                        params.height = naturalHeight.coerceAtMost(maxHeight)
                        binding.cardCanvas.layoutParams = params
                    }
                }
            }
            refreshUI()
        }

        refreshUI()
    }

    private fun setupVideoSelection(content: View) {
        val initial = model.session
        val titleView = content.findViewById<TextView>(R.id.video_selection_title)
        val title = SpannableString("Detected Faces")
        title.setSpan(ForegroundColorSpan(Color.parseColor("#842CFF")), 9, title.length, 0)
        titleView.text = title

        val list = content.findViewById<RecyclerView>(R.id.rv_video_faces)
        val facesCard = content.findViewById<androidx.cardview.widget.CardView>(R.id.video_faces_card)
        val selectAllCheck = content.findViewById<ImageView>(R.id.video_select_all_check)
        list.layoutManager = LinearLayoutManager(requireContext())
        val rowHeight = (80 * resources.displayMetrics.density).toInt()
        val maximumListHeight = (400 * resources.displayMetrics.density).toInt()
        val visibleHeight = (initial.faces.size * rowHeight).coerceAtMost(maximumListHeight)
        facesCard.visibility = if (initial.faces.isEmpty()) View.GONE else View.VISIBLE
        facesCard.layoutParams = facesCard.layoutParams.apply { height = visibleHeight }
        list.layoutParams = list.layoutParams.apply { height = visibleHeight }
        list.isNestedScrollingEnabled = initial.faces.size * rowHeight > maximumListHeight
        fun updateSelectAllState(selected: Set<String>) {
            val allIds = model.session.faces.map { it.id }.toSet()
            val allSelected = allIds.isNotEmpty() && selected.containsAll(allIds)
            selectAllCheck.setImageResource(
                if (allSelected) R.drawable.selection_select_all else R.drawable.selection_checkbox_unchecked
            )
            selectAllCheck.alpha = if (allIds.isEmpty()) 0.35f else 1f
        }
        val adapter = VideoFacesAdapter(initial.faces, initial.selected, emptyMap()) { faceId ->
            val current = model.session
            val selected = if (faceId in current.selected) current.selected - faceId else current.selected + faceId
            model.update(current.copy(selected = selected))
            videoFacesAdapter?.update(current.faces, selected)
            updateSelectAllState(selected)
        }
        videoFacesAdapter = adapter
        list.adapter = adapter
        updateSelectAllState(initial.selected)

        content.findViewById<ImageView>(R.id.video_selection_back).setOnClickListener {
            findNavController().navigateUp()
        }
        content.findViewById<View>(R.id.video_select_all).setOnClickListener {
            val current = model.session
            val allIds = current.faces.map { it.id }.toSet()
            val allSelected = allIds.isNotEmpty() && current.selected.containsAll(allIds)
            val selected = if (allSelected) emptySet() else allIds
            model.update(current.copy(selected = selected))
            videoFacesAdapter?.update(current.faces, selected)
            updateSelectAllState(selected)
        }
        content.findViewById<View>(R.id.video_continue).setOnClickListener {
            if (model.session.selected.isEmpty()) {
                Toast.makeText(requireContext(), "Select at least one face to blur", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            findNavController().navigate(R.id.action_FaceSelectionFragment_to_VideoBlurEditorFragment)
        }
        content.findViewById<View>(R.id.video_detect_again).setOnClickListener { button ->
            val nav = findNavController()
            if (button.isEnabled.not() || nav.currentDestination?.id != R.id.FaceSelectionFragment) return@setOnClickListener
            button.isEnabled = false
            val current = model.session
            model.update(current.copy(faces = emptyList(), selected = emptySet(), manual = emptyList(),
                analysisPath = "", status = ""))
            nav.navigate(R.id.action_FaceSelectionFragment_to_DetectionFragment, null,
                NavOptions.Builder().setPopUpTo(R.id.FaceSelectionFragment, true).build())
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val summaries = withContext(Dispatchers.IO) {
                runCatching { VideoAnalysisTimeline.load(initial.analysisPath).trackSummaries() }
                    .getOrDefault(emptyMap())
            }
            if (_binding != null && model.session.uri == initial.uri && videoFacesAdapter === adapter) {
                adapter.update(model.session.faces, model.session.selected, summaries)
            }
        }
    }

    private fun refreshUI() {
        val s = model.session

        // Update Overlay
        overlay.mediaWidth = s.width.coerceAtLeast(1)
        overlay.mediaHeight = s.height.coerceAtLeast(1)
        overlay.faces = s.faces
        overlay.selected = s.selected
        overlay.manual = emptyList()
        overlay.drawing = false
        overlay.invalidate()

        // Update Counts
        binding.tvDetectedCount.text = "Detected Faces(${s.faces.size})"

        // Update Select All Checkbox Icon
        val allIds = s.faces.map { it.id }.toSet()
        val isAllSelected = allIds.isNotEmpty() && s.selected.containsAll(allIds)
        binding.imgSelectAllCheck.setImageResource(R.drawable.selection_select_all)
        binding.imgSelectAllCheck.alpha = if (allIds.isEmpty()) 0.35f else 1f

        // Cancel previous thumbnail loading jobs
        thumbJobs.forEach { it.cancel() }
        thumbJobs.clear()

        // Update Faces List Adapter
        val adapter = facesAdapter
        if (adapter == null) {
            facesAdapter = FacesAdapter(s.faces, s.selected) { faceId ->
                val nextSelected = if (faceId in model.session.selected) model.session.selected - faceId
                else model.session.selected + faceId
                model.update(model.session.copy(selected = nextSelected))
                refreshUI()
            }
            binding.rvFaces.adapter = facesAdapter
        } else adapter.update(s.faces, s.selected)
        binding.listArea.post {
            if (_binding == null) return@post
            val density = resources.displayMetrics.density
            val rowHeight = (59 * density + 0.5f).toInt()
            val desired = if (s.faces.isEmpty()) 0 else (rowHeight * s.faces.size - (2 * density).toInt())
                .coerceAtMost(binding.listArea.height)
            val params = binding.cardFaces.layoutParams
            if (params.height != desired) {
                params.height = desired
                binding.cardFaces.layoutParams = params
            }
        }
    }

    private inner class FacesAdapter(
        private var items: List<EditRegion>,
        private var selectedSet: Set<String>,
        private val onItemClick: (String) -> Unit
    ) : RecyclerView.Adapter<FacesAdapter.ViewHolder>() {
        fun update(faces: List<EditRegion>, selected: Set<String>) {
            items = faces
            selectedSet = selected
            notifyDataSetChanged()
        }

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val checkIcon: ImageView = view.findViewById(R.id.img_check)
            val thumbImage: ImageView = view.findViewById(R.id.img_face_thumb)
            val titleText: TextView = view.findViewById(R.id.tv_face_title)
            val subtitleText: TextView = view.findViewById(R.id.tv_face_subtitle)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_face_selection, parent, false)
            return ViewHolder(v)
        }

        override fun getItemCount() = items.size

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            val isSelected = item.id in selectedSet

            holder.titleText.text = "Face ${position + 1}"
            holder.subtitleText.text = if (model.session.type == MediaType.VIDEO) {
                "First seen at ${item.timeUs / 1_000_000}s"
            } else {
                "Tap to preview"
            }

            // Checkbox state
            holder.checkIcon.setImageResource(
                if (isSelected) R.drawable.selection_checkbox_checked else R.drawable.selection_checkbox_unchecked
            )

            holder.itemView.setOnClickListener {
                onItemClick(item.id)
            }

            // Load Cropped Thumbnail
            val cached = thumbCache.get(item.id)
            if (cached != null) {
                holder.thumbImage.setImageBitmap(cached)
            } else {
                val ctx = requireContext().applicationContext
                val source = previewBitmap
                val s = model.session
                thumbJobs.add(viewLifecycleOwner.lifecycleScope.launch {
                    val crop = withContext(Dispatchers.IO) {
                        thumbSemaphore.withPermit {
                            runCatching {
                                val b = if (s.type == MediaType.VIDEO) {
                                    PreviewMedia.load(ctx, Uri.parse(s.uri), s.type, item.timeUs)
                                } else source
                                if (b == null) null else {
                                    val x = (item.left * b.width).toInt().coerceIn(0, b.width - 1)
                                    val y = (item.top * b.height).toInt().coerceIn(0, b.height - 1)
                                    val width = ((item.right * b.width).toInt() - x).coerceIn(1, b.width - x)
                                    val height = ((item.bottom * b.height).toInt() - y).coerceIn(1, b.height - y)
                                    val cropped = Bitmap.createBitmap(b, x, y, width, height)
                                    Bitmap.createScaledBitmap(cropped, 96, 96, true)
                                }
                            }.getOrNull()
                        }
                    }
                    if (crop != null) {
                        thumbCache.put(item.id, crop)
                        holder.thumbImage.setImageBitmap(crop)
                    }
                })
            }
        }
    }

    private inner class VideoFacesAdapter(
        private var items: List<EditRegion>,
        private var selectedSet: Set<String>,
        private var summaries: Map<String, VideoTrackSummary>,
        private val onItemClick: (String) -> Unit
    ) : RecyclerView.Adapter<VideoFacesAdapter.ViewHolder>() {
        fun update(faces: List<EditRegion>, selected: Set<String>, trackSummaries: Map<String, VideoTrackSummary> = summaries) {
            items = faces
            selectedSet = selected
            summaries = trackSummaries
            notifyDataSetChanged()
        }

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val check: ImageView = view.findViewById(R.id.img_video_face_check)
            val thumb: ImageView = view.findViewById(R.id.img_video_face_thumb)
            val title: TextView = view.findViewById(R.id.tv_video_face_title)
            val appearance: TextView = view.findViewById(R.id.tv_video_face_appearance)
            val timeRange: TextView = view.findViewById(R.id.tv_video_face_time_range)
            val divider: View = view.findViewById(R.id.video_face_row_divider)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val row = LayoutInflater.from(parent.context).inflate(R.layout.item_video_face_selection, parent, false)
            return ViewHolder(row)
        }

        override fun getItemCount() = items.size

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            val summary = summaries[item.id]
            holder.title.text = "Face ${position + 1}"
            holder.appearance.text = "Appears in ${summary?.observedFrames ?: 1} frames"
            val firstSeen = summary?.firstSeenUs ?: item.timeUs
            val lastSeen = summary?.lastSeenUs ?: item.timeUs
            holder.timeRange.text = "${formatTimestamp(firstSeen)}-${formatTimestamp(lastSeen)}"
            holder.check.setImageResource(if (item.id in selectedSet)
                R.drawable.selection_checkbox_checked else R.drawable.selection_checkbox_unchecked)
            holder.divider.visibility = if (position == items.lastIndex) View.GONE else View.VISIBLE
            holder.itemView.setOnClickListener { onItemClick(item.id) }

            val cached = thumbCache.get(item.id)
            holder.thumb.setTag(R.id.img_video_face_thumb, item.id)
            if (cached != null) {
                holder.thumb.setImageBitmap(cached)
            } else {
                holder.thumb.setImageDrawable(null)
                val appContext = requireContext().applicationContext
                val sourceSession = model.session
                thumbJobs.add(viewLifecycleOwner.lifecycleScope.launch {
                    val crop = withContext(Dispatchers.IO) {
                        thumbSemaphore.withPermit {
                            runCatching { loadVideoFaceThumbnail(appContext, sourceSession, item) }.getOrNull()
                        }
                    }
                    if (crop != null) {
                        thumbCache.put(item.id, crop)
                        if (_binding != null && holder.thumb.getTag(R.id.img_video_face_thumb) == item.id) {
                            holder.thumb.setImageBitmap(crop)
                        }
                    }
                })
            }
        }
    }

    private fun loadVideoFaceThumbnail(context: android.content.Context, session: com.example.faceblur.model.EditSession,
        region: EditRegion): Bitmap? {
        val source = PreviewMedia.load(context, Uri.parse(session.uri), MediaType.VIDEO, region.timeUs) ?: return null
        try {
            val padX = (region.right - region.left) * 0.12f
            val padY = (region.bottom - region.top) * 0.12f
            val left = ((region.left - padX) * source.width).toInt().coerceIn(0, source.width - 1)
            val top = ((region.top - padY) * source.height).toInt().coerceIn(0, source.height - 1)
            val right = ((region.right + padX) * source.width).toInt().coerceIn(left + 1, source.width)
            val bottom = ((region.bottom + padY) * source.height).toInt().coerceIn(top + 1, source.height)
            val faceCrop = Bitmap.createBitmap(source, left, top, right - left, bottom - top)
            val scaled = Bitmap.createScaledBitmap(faceCrop, 120, 120, true)
            if (faceCrop !== source && faceCrop !== scaled) faceCrop.recycle()
            return if (scaled === source) Bitmap.createBitmap(source) else scaled
        } finally {
            source.recycle()
        }
    }

    private fun formatTimestamp(timeUs: Long): String {
        val totalSeconds = (timeUs.coerceAtLeast(0L) / 1_000_000L)
        val hours = totalSeconds / 3_600L
        val minutes = (totalSeconds / 60L) % 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.ROOT, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    override fun onDestroyView() {
        thumbJobs.forEach { it.cancel() }
        thumbJobs.clear()
        facesAdapter = null
        videoFacesAdapter = null
        _binding = null
        super.onDestroyView()
    }
}
