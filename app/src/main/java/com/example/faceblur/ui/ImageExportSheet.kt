package com.example.faceblur.ui

import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.RadioButton
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.example.faceblur.R
import com.example.faceblur.databinding.ItemExportFormatBinding
import com.example.faceblur.databinding.SheetImageExportBinding
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlin.math.roundToInt

class ImageExportSheet : BottomSheetDialogFragment() {
    private var _binding: SheetImageExportBinding? = null
    private val binding get() = _binding!!
    private var selected = "JPEG"
    private var saving = false
    private var error: String? = null

    override fun getTheme() = R.style.ImageExportDialog

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetImageExportBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        selected = savedInstanceState?.getString("format") ?: arguments?.getString("format") ?: "JPEG"
        error = savedInstanceState?.getString("error")
        val density = resources.displayMetrics.density
        ViewCompat.setOnApplyWindowInsetsListener(view) { root, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val margin = (16 * density).roundToInt()
            root.updatePadding(left = bars.left + margin, right = bars.right + margin,
                bottom = maxOf((50 * density).roundToInt(), bars.bottom + (12 * density).roundToInt()))
            insets
        }
        option(binding.formatJpeg, "JPEG", R.drawable.export_jpeg, "JPEG(Compressed)",
            "Smaller file size, good for sharing and most compatible.")
        option(binding.formatJpegHigh, "JPEG_HIGH", R.drawable.export_high, "JPEG(Lossless)",
            "Highest JPEG quality. Larger file size.")
        option(binding.formatPng, "PNG", R.drawable.export_png, "PNG",
            "Best quality with transparency support. Larger file size.")
        binding.btnSavePhoto.setOnClickListener {
            if (saving || parentFragmentManager.isStateSaved) return@setOnClickListener
            setSaving(true)
            parentFragmentManager.setFragmentResult("imageExport", Bundle().apply { putString("format", selected) })
        }
        updateOptions()
        setSaving(saving)
    }

    override fun onStart() {
        super.onStart()
        val modal = requireDialog() as BottomSheetDialog
        modal.window?.setDimAmount(135f / 255f)
        modal.behavior.apply {
            skipCollapsed = true
            state = BottomSheetBehavior.STATE_EXPANDED
            isDraggable = !saving
        }
        ViewCompat.requestApplyInsets(binding.root)
    }

    private fun option(row: ItemExportFormatBinding, format: String, icon: Int, title: String, body: String) {
        row.icon.setImageResource(icon)
        row.title.text = title
        row.description.text = body
        // Figma constrains the first description to two lines, leaving more room on the other rows.
        if (format == "JPEG") row.description.maxWidth = (231 * resources.displayMetrics.density).roundToInt()
        row.root.accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = RadioButton::class.java.name
                info.isCheckable = true
                if (Build.VERSION.SDK_INT >= 36) {
                    info.setChecked(if (host.isSelected) AccessibilityNodeInfo.CHECKED_STATE_TRUE else AccessibilityNodeInfo.CHECKED_STATE_FALSE)
                } else {
                    @Suppress("DEPRECATION")
                    info.isChecked = host.isSelected
                }
            }
        }
        row.root.setOnClickListener {
            if (!saving) {
                selected = format
                updateOptions()
            }
        }
    }

    private fun updateOptions() {
        fun check(row: ItemExportFormatBinding, format: String) {
            row.root.isSelected = selected == format
            row.indicator.setImageResource(if (row.root.isSelected) R.drawable.export_selected else R.drawable.export_unselected)
        }
        check(binding.formatJpeg, "JPEG")
        check(binding.formatJpegHigh, "JPEG_HIGH")
        check(binding.formatPng, "PNG")
    }

    fun setSaving(active: Boolean) {
        saving = active
        if (active) error = null
        isCancelable = !active
        (dialog as? BottomSheetDialog)?.behavior?.isDraggable = !active
        _binding?.apply {
            btnSavePhoto.isEnabled = !active
            formatJpeg.root.isEnabled = !active
            formatJpegHigh.root.isEnabled = !active
            formatPng.root.isEnabled = !active
            loading.isVisible = active
            saveIcon.isVisible = !active
            saveLabel.text = if (active) "Saving…" else "Save Photo"
            exportError.text = error
            exportError.isVisible = error != null
        }
    }

    fun showError(message: String) {
        error = message
        setSaving(false)
        _binding?.exportError?.let { label ->
            label.post { label.requestRectangleOnScreen(android.graphics.Rect(0, 0, label.width, label.height)) }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("format", selected)
        outState.putString("error", error)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
