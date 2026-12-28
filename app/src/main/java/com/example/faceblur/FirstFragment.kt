package com.example.faceblur

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.navigation.navGraphViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.faceblur.core.RecentEditsRepository
import com.example.faceblur.databinding.FragmentFirstBinding
import com.example.faceblur.model.EditSession
import com.example.faceblur.model.MediaType
import com.example.faceblur.ui.EditSessionViewModel
import com.example.faceblur.ui.adapter.RecentEditsHorizontalAdapter

class FirstFragment : Fragment() {
    private var _binding: FragmentFirstBinding? = null
    private val binding get() = _binding!!
    private val session: EditSessionViewModel by navGraphViewModels(R.id.nav_graph)
    private lateinit var adapter: RecentEditsHorizontalAdapter
    private var pendingAction = "MEDIA"
    private val picker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { accept(it) }
    }
    private val fallback = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { accept(it) }
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingAction = savedInstanceState?.getString("pendingAction") ?: "MEDIA"
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("pendingAction", pendingAction)
        super.onSaveInstanceState(outState)
    }
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentFirstBinding.inflate(inflater, container, false)
        return binding.root
    }
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.heroBanner.background = com.example.faceblur.ui.widget.HomeHeroGradientDrawable(
            resources.displayMetrics.density
        )
        adapter = RecentEditsHorizontalAdapter(emptyList()) { item ->
            findNavController().navigate(R.id.action_FirstFragment_to_ExportResultFragment, Bundle().apply {
                putString("resultUri", item.filePath); putString("mediaType", item.mediaType.name)
                putString("title", item.title); putBoolean("previewOnly", true)
            })
        }
        binding.rvRecentEdits.layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
        binding.rvRecentEdits.adapter = adapter
        binding.btnImport.setOnClickListener { launchPicker("MEDIA") }
        binding.cardBlurFaces.setOnClickListener { launchPicker("FACES") }
        binding.cardBlurBg.setOnClickListener { launchPicker("BACKGROUND") }
        binding.cardBlurMedia.setOnClickListener { launchPicker("MEDIA") }
        binding.tvSeeAll.setOnClickListener { findNavController().navigate(R.id.RecentsFragment) }
        binding.btnPro.setOnClickListener { findNavController().navigate(R.id.action_FirstFragment_to_PremiumFragment) }
    }
    private fun launchPicker(action: String) {
        pendingAction = action
        val imageOnly = action == "BACKGROUND"
        if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(requireContext())) {
            val type = if (imageOnly) ActivityResultContracts.PickVisualMedia.ImageOnly else ActivityResultContracts.PickVisualMedia.ImageAndVideo
            picker.launch(PickVisualMediaRequest(type))
        } else fallback.launch(if (imageOnly) "image/*" else "*/*")
    }
    private fun accept(uri: Uri) {
        val mime = requireContext().contentResolver.getType(uri).orEmpty()
        val type = when {
            mime.startsWith("image/") -> MediaType.IMAGE
            mime.startsWith("video/") && pendingAction != "BACKGROUND" -> MediaType.VIDEO
            else -> { android.widget.Toast.makeText(context, "Unsupported media", android.widget.Toast.LENGTH_SHORT).show(); return }
        }
        runCatching { requireContext().contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        session.reset(EditSession(uri = uri.toString(), type = type, action = pendingAction))
        findNavController().navigate(R.id.action_FirstFragment_to_DetectionFragment)
    }
    override fun onResume() {
        super.onResume()
        val items = RecentEditsRepository(requireContext()).getRecentEdits()
        binding.containerRecentEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        binding.rvRecentEdits.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        adapter.updateItems(items)
    }
    override fun onDestroyView() { _binding = null; super.onDestroyView() }
}
