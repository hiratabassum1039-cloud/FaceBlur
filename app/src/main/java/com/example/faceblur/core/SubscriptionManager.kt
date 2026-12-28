package com.example.faceblur.core

import android.content.Context
import android.content.SharedPreferences

/**
 * SharedPreferences storage for managing user's Premium subscription status and plan details.
 */
class SubscriptionManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var isPremium: Boolean
        get() = prefs.getBoolean(KEY_IS_PREMIUM, false)
        set(value) {
            prefs.edit().putBoolean(KEY_IS_PREMIUM, value).apply()
        }

    var planName: String
        get() = prefs.getString(KEY_PLAN_NAME, DEFAULT_PLAN) ?: DEFAULT_PLAN
        set(value) {
            prefs.edit().putString(KEY_PLAN_NAME, value).apply()
        }

    fun updateSubscription(isPremium: Boolean, planName: String) {
        prefs.edit()
            .putBoolean(KEY_IS_PREMIUM, isPremium)
            .putString(KEY_PLAN_NAME, planName)
            .apply()
    }

    fun resetSubscription() {
        prefs.edit()
            .putBoolean(KEY_IS_PREMIUM, false)
            .putString(KEY_PLAN_NAME, DEFAULT_PLAN)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "faceblur_subscription_prefs"
        private const val KEY_IS_PREMIUM = "is_premium"
        private const val KEY_PLAN_NAME = "plan_name"
        const val DEFAULT_PLAN = "Free Plan"
        const val PRO_MONTHLY_PLAN = "Pro Monthly"
        const val PRO_YEARLY_PLAN = "Pro Yearly"
        const val PRO_LIFETIME_PLAN = "Pro Lifetime"
    }
}
