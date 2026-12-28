package com.example.faceblur.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.faceblur.R
import com.example.faceblur.core.AppPreferences
import com.example.faceblur.core.BillingGateway
import com.example.faceblur.core.BillingResult
import com.example.faceblur.core.UnconfiguredBillingGateway
import com.example.faceblur.databinding.FragmentSettingsBinding
import com.example.faceblur.databinding.SettingsRowBinding
import com.example.faceblur.ui.widget.SettingsPremiumGradientDrawable
import java.io.File
import java.util.Locale

class SettingsFragment : Fragment() {
    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!
    private val billing: BillingGateway = UnconfiguredBillingGateway()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val prefs = AppPreferences(requireContext())
        binding.premiumCard.background = SettingsPremiumGradientDrawable(resources.displayMetrics.density)
        renderPremium()
        binding.btnPremiumAction.setOnClickListener {
            if (billing.verifiedEntitlement) billing.manage(::showBillingResult)
            else findNavController().navigate(R.id.action_SettingsFragment_to_PremiumFragment)
        }

        bindRow(binding.rowAutoDetection, R.drawable.settings_auto_detection, R.string.settings_auto_detection)
        bindRow(binding.rowSaveOriginal, R.drawable.settings_save_original, R.string.settings_save_original)
        bindRow(binding.rowExportQuality, R.drawable.settings_quality, R.string.settings_export_quality, R.drawable.settings_down)
        bindRow(binding.rowTheme, R.drawable.settings_theme, R.string.settings_theme, R.drawable.settings_down)
        bindRow(binding.rowLanguage, R.drawable.settings_language, R.string.settings_language, R.drawable.settings_down, last = true)
        bindRow(binding.rowPrivacy, R.drawable.settings_privacy, R.string.settings_privacy, R.drawable.settings_right, height = 46)
        bindRow(binding.rowSecurity, R.drawable.settings_security, R.string.settings_security, R.drawable.settings_right_security, height = 46)
        bindRow(binding.rowClearCache, R.drawable.settings_cache, R.string.settings_cache, R.drawable.settings_right_privacy, last = true, height = 46)
        bindRow(binding.rowHelp, R.drawable.settings_help, R.string.settings_help, R.drawable.settings_right, height = 43)
        bindRow(binding.rowContact, R.drawable.settings_contact, R.string.settings_contact, R.drawable.settings_right, height = 43)
        bindRow(binding.rowRate, R.drawable.settings_rate, R.string.settings_rate, R.drawable.settings_right, last = true, height = 43)

        listOf(binding.rowAutoDetection, binding.rowSaveOriginal).forEach {
            val body = it.rowBody
            body.setPaddingRelative(body.paddingStart, body.paddingTop, dp(13), body.paddingBottom)
        }

        val auto = binding.rowAutoDetection.switchControl
        auto.visibility = View.VISIBLE
        auto.contentDescription = getString(R.string.settings_auto_detection)
        auto.isChecked = prefs.autoDetect
        auto.setOnCheckedChangeListener { _, checked -> prefs.autoDetect = checked }
        binding.rowAutoDetection.rowBody.setOnClickListener { auto.isChecked = !auto.isChecked }

        val original = binding.rowSaveOriginal.switchControl
        original.setArtwork(R.drawable.settings_switch_save)
        original.visibility = View.VISIBLE
        original.contentDescription = getString(R.string.settings_save_original)
        original.isChecked = prefs.saveOriginal
        original.setOnCheckedChangeListener { button, checked ->
            if (checked) AlertDialog.Builder(requireContext()).setTitle("Save original photos?")
                .setMessage("Unblurred originals will also be saved to the gallery.")
                .setPositiveButton("Enable") { _, _ -> prefs.saveOriginal = true }
                .setNegativeButton("Cancel") { _, _ -> button.isChecked = false }
                .setOnCancelListener { button.isChecked = false }.show()
            else prefs.saveOriginal = false
        }
        binding.rowSaveOriginal.rowBody.setOnClickListener { original.isChecked = !original.isChecked }

        binding.rowExportQuality.rowBody.setOnClickListener {
            AlertDialog.Builder(requireContext()).setTitle("JPEG export quality")
                .setSingleChoiceItems(arrayOf("High", "Standard"), if (prefs.quality == "High") 0 else 1) { dialog, i ->
                    prefs.quality = if (i == 0) "High" else "Standard"
                    binding.rowExportQuality.rowValue.text = prefs.quality
                    dialog.dismiss()
                }.show()
        }
        binding.rowLanguage.rowBody.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 33) {
                val intent = Intent(android.provider.Settings.ACTION_APP_LOCALE_SETTINGS, Uri.parse("package:" + requireContext().packageName))
                if (intent.resolveActivity(requireContext().packageManager) != null) startActivity(intent)
                else message("Language", "English is the available app language.")
            } else message("Language", "English is the available app language.")
        }
        binding.rowTheme.rowBody.setOnClickListener {
            val choices = arrayOf("System", "Light", "Dark")
            AlertDialog.Builder(requireContext()).setTitle("App theme")
                .setSingleChoiceItems(choices, choices.indexOf(prefs.theme)) { dialog, i ->
                    prefs.theme = choices[i]
                    binding.rowTheme.rowValue.text = prefs.theme
                    dialog.dismiss()
                    AppCompatDelegate.setDefaultNightMode(listOf(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
                        AppCompatDelegate.MODE_NIGHT_NO, AppCompatDelegate.MODE_NIGHT_YES)[i])
                }.show()
        }
        val cache = File(requireContext().cacheDir, "thumbnails")
        binding.rowClearCache.rowBody.setOnClickListener {
            AlertDialog.Builder(requireContext()).setTitle("Clear cached thumbnails?")
                .setMessage("Saved gallery media and history will be kept.")
                .setNegativeButton("Cancel", null).setPositiveButton("Clear") { _, _ ->
                    cache.listFiles()?.filter { it.isFile }?.forEach { it.delete() }
                    refreshValues()
                }.show()
        }
        binding.rowPrivacy.rowBody.setOnClickListener { message("Privacy Policy", "Face detection and blur processing run on this device. Saved media is placed in your gallery.") }
        binding.rowSecurity.rowBody.setOnClickListener { message("Data Security", "Original photos are saved only when Save Original Photo is enabled. You can remove exported media from your gallery.") }
        binding.rowHelp.rowBody.setOnClickListener { message("Help & FAQ", "Import media, select faces or draw regions, choose an effect and export the result.") }
        binding.rowContact.rowBody.setOnClickListener {
            try { startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))) }
            catch (_: ActivityNotFoundException) { message("Contact Us", "No email application is available.") }
        }
        binding.rowRate.rowBody.setOnClickListener {
            try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + requireContext().packageName))) }
            catch (_: ActivityNotFoundException) { message("Rate Us", "No store application is available.") }
        }
        refreshValues()
    }

    private fun bindRow(
        row: SettingsRowBinding, @DrawableRes icon: Int, @StringRes label: Int,
        @DrawableRes arrow: Int = 0, last: Boolean = false, height: Int = 47
    ) {
        row.rowBody.minimumHeight = dp(height)
        row.rowIcon.setImageResource(icon)
        row.rowLabel.setText(label)
        row.rowDivider.visibility = if (last) View.GONE else View.VISIBLE
        if (arrow != 0) {
            row.rowArrow.setImageResource(arrow)
            row.rowArrow.visibility = View.VISIBLE
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun renderPremium() {
        val active = billing.verifiedEntitlement
        binding.tvPremiumTitle.setText(if (active) R.string.settings_premium_active else R.string.settings_unlock_premium)
        binding.tvPremiumSubtitle.setText(if (active) R.string.settings_premium_active_description else R.string.settings_premium_description)
        val action = if (active) R.string.settings_manage_plan else R.string.settings_buy_now
        binding.tvPremiumAction.setText(action)
        binding.btnPremiumAction.contentDescription = getString(action)
        binding.tvPremiumAction.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun refreshValues() {
        val prefs = AppPreferences(requireContext())
        binding.rowExportQuality.rowValue.apply { text = prefs.quality; visibility = View.VISIBLE }
        binding.rowTheme.rowValue.apply { text = prefs.theme; visibility = View.VISIBLE }
        val locale = AppCompatDelegate.getApplicationLocales().get(0)
        binding.rowLanguage.rowValue.apply {
            text = locale?.getDisplayLanguage(Locale.ENGLISH) ?: "English"
            visibility = View.VISIBLE
        }
        val cache = File(requireContext().cacheDir, "thumbnails")
        val bytes = cache.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
        binding.rowClearCache.rowValue.apply {
            text = "%.1f MB".format(Locale.US, bytes / 1048576.0)
            visibility = View.VISIBLE
        }
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) { renderPremium(); refreshValues() }
    }

    private fun showBillingResult(result: BillingResult) {
        activity?.runOnUiThread {
            if (_binding == null || !isAdded) return@runOnUiThread
            val text = when (result) {
                BillingResult.Pending -> "Subscription management is pending."
                BillingResult.Cancelled -> "Subscription management cancelled."
                is BillingResult.Failed -> result.message
                is BillingResult.Unavailable -> result.message
                is BillingResult.Verified -> "Subscription verified."
            }
            message("Premium", text)
            renderPremium()
        }
    }

    private fun message(title: String, text: String) {
        AlertDialog.Builder(requireContext()).setTitle(title).setMessage(text).setPositiveButton("OK", null).show()
    }

    override fun onDestroyView() { _binding = null; super.onDestroyView() }
}
