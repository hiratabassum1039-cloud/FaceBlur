package com.example.faceblur.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.faceblur.R
import com.example.faceblur.core.*
import com.example.faceblur.databinding.FragmentPremiumBinding
import com.example.faceblur.databinding.PremiumPlanBinding

class PremiumFragment : Fragment() {
    private var _binding: FragmentPremiumBinding? = null
    private val binding get() = _binding!!
    private val billing: BillingGateway = UnconfiguredBillingGateway()
    private var period = PlanPeriod.YEARLY

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentPremiumBinding.inflate(inflater, container, false)
        period = savedInstanceState?.getString("period")?.let { runCatching { PlanPeriod.valueOf(it) }.getOrNull() } ?: PlanPeriod.YEARLY
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        val plans = listOf(
            Triple(binding.annual, PlanPeriod.YEARLY, "Annual"),
            Triple(binding.monthly, PlanPeriod.MONTHLY, "Monthly"),
            Triple(binding.weekly, PlanPeriod.WEEKLY, "Weekly")
        )
        val offers = billing.offers.associateBy { it.period }
        fun render() {
            plans.forEach { (card, p, title) ->
                val selected = p == period
                card.root.setBackgroundResource(if (selected) R.drawable.premium_plan_selected else R.drawable.premium_plan_normal)
                card.planTitle.text = title
                card.planSubtitle.text = when (p) {
                    PlanPeriod.YEARLY -> "Build once a year"
                    PlanPeriod.MONTHLY -> "Build every month"
                    PlanPeriod.WEEKLY -> "Build every week"
                }
                card.planIcon.setImageResource(when (p) {
                    PlanPeriod.YEARLY -> R.drawable.premium_annual
                    PlanPeriod.MONTHLY -> R.drawable.premium_monthly
                    PlanPeriod.WEEKLY -> R.drawable.premium_weekly
                })
                card.planIcon.layoutParams = (card.planIcon.layoutParams as FrameLayout.LayoutParams).apply {
                    width = dp(if (p == PlanPeriod.YEARLY) 31 else 24)
                    height = width
                }
                card.planRadio.setImageResource(if (selected) R.drawable.premium_selected else R.drawable.premium_radio)
                card.popularBadge.visibility = if (p == PlanPeriod.YEARLY) View.VISIBLE else View.GONE
                card.planContent.layoutParams = (card.planContent.layoutParams as FrameLayout.LayoutParams).apply {
                    height = if (p == PlanPeriod.YEARLY) dp(60) else ViewGroup.LayoutParams.MATCH_PARENT
                }
                card.planPrice.text = offers[p]?.formattedPrice ?: when (p) {
                    PlanPeriod.YEARLY -> "$19.99"
                    PlanPeriod.MONTHLY -> "$4.99"
                    PlanPeriod.WEEKLY -> "$1.99"
                }
                card.root.isSelected = selected
            }
            val offer = offers[period]
            val trial = offer?.trialDays?.takeIf { it > 0 } ?: 7
            binding.trialBadge.text = if (trial > 0) "7-Day Free Trial" else "Premium plans"
            binding.ctaText.text = when {
                billing.verifiedEntitlement -> "Manage Plan"
                trial > 0 -> "Start 7-Day Free Trial"
                else -> "Continue to Premium"
            }
            val unit = when (period) {
                PlanPeriod.YEARLY -> "year"
                PlanPeriod.MONTHLY -> "month"
                PlanPeriod.WEEKLY -> "week"
            }
            val displayPrice = offer?.formattedPrice ?: when (period) {
                PlanPeriod.YEARLY -> "$19.99"
                PlanPeriod.MONTHLY -> "$4.99"
                PlanPeriod.WEEKLY -> "$1.99"
            }
            binding.disclaimer.text = "After 7-days, you’ll be charged $displayPrice/$unit.\nCancel anytime."
        }
        plans.forEach { (card, p, _) -> card.root.setOnClickListener { period = p; render() } }
        render()
        binding.btnBuyNow.setOnClickListener {
            if (billing.verifiedEntitlement) billing.manage(::handleResult)
            else if (!billing.available || period !in offers) handleResult(BillingResult.Unavailable("Billing is not configured or this plan is unavailable."))
            else billing.purchase(period, ::handleResult)
        }
        binding.restore.setOnClickListener { billing.restore(::handleResult) }
        binding.privacy.setOnClickListener {
            message("Privacy Policy", "Face detection and blur processing run on this device. Saved media is placed in your gallery.")
        }
        binding.terms.setOnClickListener { message("Terms of Use", "Terms of Use are not configured in this app.") }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()

    private fun message(title: String, text: String) {
        if (isAdded && _binding != null) AlertDialog.Builder(requireContext()).setTitle(title).setMessage(text).setPositiveButton("OK", null).show()
    }

    private fun handleResult(result: BillingResult) {
        val host = activity ?: return
        host.runOnUiThread {
            if (_binding == null || !isAdded) return@runOnUiThread
            val text = when (result) {
                BillingResult.Pending -> "Purchase pending. Access will update after verification."
                BillingResult.Cancelled -> "Purchase cancelled."
                is BillingResult.Failed -> result.message
                is BillingResult.Unavailable -> result.message
                is BillingResult.Verified -> {
                    SubscriptionManager(requireContext()).updateSubscription(true, result.planName)
                    if (result.restored) "Purchase restored and verified." else "Purchase verified."
                }
            }
            message("Premium", text)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("period", period.name)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() { _binding = null; super.onDestroyView() }
}
