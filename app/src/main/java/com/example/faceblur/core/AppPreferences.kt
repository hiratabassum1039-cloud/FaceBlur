package com.example.faceblur.core

import android.content.Context

class AppPreferences(context: Context) {
    private val prefs=context.applicationContext.getSharedPreferences("faceblur_settings",Context.MODE_PRIVATE)
    var autoDetect: Boolean
        get()=prefs.getBoolean("autoDetect",true)
        set(v) { prefs.edit().putBoolean("autoDetect",v).apply() }
    var saveOriginal: Boolean
        get()=prefs.getBoolean("saveOriginal",false)
        set(v) { prefs.edit().putBoolean("saveOriginal",v).apply() }
    var quality: String
        get()=prefs.getString("quality","High") ?: "High"
        set(v) { prefs.edit().putString("quality",v).apply() }
    var theme: String
        get()=prefs.getString("theme","System") ?: "System"
        set(v) { prefs.edit().putString("theme",v).apply() }
}