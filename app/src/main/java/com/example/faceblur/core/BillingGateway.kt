package com.example.faceblur.core

enum class PlanPeriod { MONTHLY, YEARLY, WEEKLY }

data class BillingOffer(val period: PlanPeriod, val formattedPrice: String, val trialDays: Int? = null)

sealed interface BillingResult {
    data object Pending : BillingResult
    data object Cancelled : BillingResult
    data class Failed(val message: String) : BillingResult
    data class Unavailable(val message: String) : BillingResult
    /** Emitted only after the provider verifies the entitlement, including on restore. */
    data class Verified(val planName: String, val restored: Boolean) : BillingResult
}

/** Implementations must obtain offers from the store and verify purchases before emitting Verified. */
interface BillingGateway {
    val available: Boolean
    val verifiedEntitlement: Boolean
    val offers: List<BillingOffer>
    fun purchase(period: PlanPeriod, onResult: (BillingResult) -> Unit)
    fun restore(onResult: (BillingResult) -> Unit)
    fun manage(onResult: (BillingResult) -> Unit)
}

class UnconfiguredBillingGateway : BillingGateway {
    override val available = false
    override val verifiedEntitlement = false
    override val offers = emptyList<BillingOffer>()
    override fun purchase(period: PlanPeriod, onResult: (BillingResult) -> Unit) =
        onResult(BillingResult.Unavailable("Billing is not configured."))
    override fun restore(onResult: (BillingResult) -> Unit) =
        onResult(BillingResult.Unavailable("Purchase restoration is not configured."))
    override fun manage(onResult: (BillingResult) -> Unit) =
        onResult(BillingResult.Unavailable("Subscription management is not configured."))
}
