package com.example.faceblur.ui

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import androidx.navigation.navGraphViewModels
import com.example.faceblur.R
import com.example.faceblur.databinding.FragmentDetectionBinding
import com.example.faceblur.model.EditSession
import com.example.faceblur.model.MediaType
import kotlinx.coroutines.launch

class DetectionFragment : Fragment() {
    private var _binding: FragmentDetectionBinding? = null
    private val binding get() = _binding!!
    private val sessionModel: EditSessionViewModel by navGraphViewModels(R.id.nav_graph)
    private val detection: DetectionViewModel by viewModels()

    private val picker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(::accept)
    }
    private val fallback = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let(::accept)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentDetectionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val video = sessionModel.session.type == MediaType.VIDEO
        val titleText = if (video) "Analyzing Video" else "Detecting Faces"
        val title = SpannableString(titleText)
        title.setSpan(ForegroundColorSpan(Color.rgb(132, 44, 255)), 10, title.length, 0)
        binding.tvTitle.text = title
        binding.cardPreview.videoAnalysis = video
        binding.imgPreview.scaleType = if (video) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
        if (video) {
            binding.tvSubtitle.text = "AI is scanning your video to track faces across frames."
            binding.tvPrivacy.text = "Your videos are private and never leaves your device."
            (binding.cardPreview.layoutParams as ViewGroup.MarginLayoutParams).apply {
                topMargin = (61 * resources.displayMetrics.density).toInt()
                binding.cardPreview.layoutParams = this
            }
            (binding.progressContent.layoutParams as ViewGroup.MarginLayoutParams).apply {
                topMargin = (29 * resources.displayMetrics.density).toInt()
                binding.progressContent.layoutParams = this
            }
            (binding.videoMetrics.layoutParams as ViewGroup.MarginLayoutParams).apply {
                topMargin = (30 * resources.displayMetrics.density).toInt()
                binding.videoMetrics.layoutParams = this
            }
            (binding.privacyNote.layoutParams as ViewGroup.MarginLayoutParams).apply {
                topMargin = (46 * resources.displayMetrics.density).toInt()
                binding.privacyNote.layoutParams = this
            }
        }
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnRetry.setOnClickListener {
            detection.start(requireContext(), sessionModel.session, retry = true)
        }
        binding.btnManual.setOnClickListener {
            if (sessionModel.session.width > 0 && sessionModel.session.height > 0) {
                navigateFromDetection(R.id.action_DetectionFragment_to_ManualSelectFragment)
            }
        }
        binding.btnChoose.setOnClickListener { chooseMedia() }
        detection.start(requireContext(), sessionModel.session)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                detection.state.collect { state ->
                    if (_binding == null || findNavController().currentDestination?.id != R.id.DetectionFragment) return@collect
                    when (state) {
                        DetectionState.Idle -> Unit
                        is DetectionState.Scanning -> if (state.uri == sessionModel.session.uri) showScanning(state)
                        is DetectionState.Failed -> if (state.session.uri == sessionModel.session.uri) {
                            sessionModel.update(state.session)
                            showFailure(state)
                        }
                        is DetectionState.Complete -> if (state.session.uri == sessionModel.session.uri) {
                            sessionModel.update(if (state.session.action == "BACKGROUND")
                                state.session.copy(effect = "BACKGROUND_BLUR") else state.session)
                            val destination = if (state.session.action == "BACKGROUND")
                                R.id.action_DetectionFragment_to_BlurOptionFragment
                            else R.id.action_DetectionFragment_to_FaceSelectionFragment
                            navigateFromDetection(destination)
                        }
                    }
                }
            }
        }
    }

    private fun showScanning(state: DetectionState.Scanning) = with(binding) {
        val video = sessionModel.session.type == MediaType.VIDEO
        cardPreview.errorState = false
        cardPreview.videoAnalysis = video
        state.image?.let { imgPreview.setImageBitmap(it) }
        scanIcon.visibility = if (state.image != null) View.VISIBLE else View.GONE
        errorOverlay.visibility = View.GONE
        progressContent.visibility = View.VISIBLE
        infoCard.visibility = View.VISIBLE
        videoMetrics.visibility = if (video) View.VISIBLE else View.GONE
        errorActions.visibility = View.GONE
        val density = resources.displayMetrics.density
        val infoParams = infoCard.layoutParams as ViewGroup.MarginLayoutParams
        infoParams.topMargin = ((if (video) 31 else 70) * density).toInt()
        infoCard.layoutParams = infoParams
        infoCard.minimumHeight = ((if (video) 91 else 96) * density).toInt()
        val hasProgress = state.total > 0
        tvStatus.text = if (hasProgress) "${(state.done * 100L / state.total).toInt().coerceIn(0, 100)}%" else "Scanning…"
        tvProgressDetail.text = if (video && hasProgress) "Analyzing frame ${state.done} of ${state.total}"
            else "Please wait a moment..."
        tvFacesFound.text = state.facesFound.toString()
        tvFramesProcessed.text = state.done.toString()
        tvTrackingStatus.text = "Tracking"
        tvTrackingStatusValue.text = "In Progress"
        if (video) {
            tvInfoTitle.text = "Tracking faces across frames"
            tvInfoBody.text = "This may take a few seconds depending on the video length and faces."
        } else {
            tvInfoTitle.text = "AI is working"
            tvInfoBody.text = "This may take a few seconds\ndepending on the number of faces."
        }
        if (hasProgress) {
            if (analysisProgress.isIndeterminate) analysisProgress.isIndeterminate = false
            analysisProgress.max = state.total
            analysisProgress.setProgressCompat(state.done.coerceIn(0, state.total), true)
        } else if (!analysisProgress.isIndeterminate) analysisProgress.isIndeterminate = true
    }

    private fun showFailure(state: DetectionState.Failed) = with(binding) {
        val video = state.session.type == MediaType.VIDEO
        val noFaces = state.session.status == "NO_FACES"
        cardPreview.errorState = true
        cardPreview.videoAnalysis = video
        imgPreview.setImageBitmap(state.image)
        scanIcon.visibility = View.GONE
        errorOverlay.visibility = View.VISIBLE
        progressContent.visibility = View.GONE
        infoCard.visibility = View.GONE
        videoMetrics.visibility = View.GONE
        errorActions.visibility = View.VISIBLE
        errorTitle.text = if (noFaces) "No face Detected" else if (video) "Video analysis failed" else "Analysis failed"
        errorMessage.text = if (noFaces) {
            if (video) "We couldn’t automatically\ndetect any faces in this video."
            else "We couldn’t automatically\ndetect any faces in this photo."
        } else if (video) "Couldn't analyze this video. Please try again." else state.message
        btnManual.visibility = if (state.session.width > 0 && state.session.height > 0) View.VISIBLE else View.GONE
        chooseTitle.text = if (video) "Choose Another Video" else "Choose Another Photo"
        chooseSubtitle.text = if (video) "Select a different video from your gallery" else "Select a different photo from your gallery"
    }

    private fun navigateFromDetection(action: Int) {
        if (findNavController().currentDestination?.id != R.id.DetectionFragment) return
        val options = NavOptions.Builder().setPopUpTo(R.id.DetectionFragment, true).build()
        findNavController().navigate(action, null, options)
    }

    private fun chooseMedia() {
        val video = sessionModel.session.type == MediaType.VIDEO
        if (ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(requireContext())) {
            val type = if (video) ActivityResultContracts.PickVisualMedia.VideoOnly else ActivityResultContracts.PickVisualMedia.ImageOnly
            picker.launch(PickVisualMediaRequest(type))
        } else fallback.launch(if (video) "video/*" else "image/*")
    }

    private fun accept(uri: Uri) {
        val mime = requireContext().contentResolver.getType(uri).orEmpty()
        val type = when {
            mime.startsWith("image/") -> MediaType.IMAGE
            mime.startsWith("video/") -> MediaType.VIDEO
            else -> {
                Toast.makeText(context, "Unsupported media", Toast.LENGTH_SHORT).show()
                return
            }
        }
        runCatching { requireContext().contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        val next = EditSession(
            uri = uri.toString(),
            type = type,
            action = sessionModel.session.action,
            intensity = if (type == MediaType.IMAGE) 60 else 25
        )
        sessionModel.reset(next)
        if (_binding != null) {
            binding.imgPreview.setImageDrawable(null)
            detection.start(requireContext(), next, retry = true)
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
