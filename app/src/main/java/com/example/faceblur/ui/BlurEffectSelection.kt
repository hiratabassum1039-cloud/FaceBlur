package com.example.faceblur.ui

/** UI state is derived from the one effect value stored in the edit session. */
data class BlurEffectSelection(private val effect: String) {
    val gaussian: Boolean get() = effect == "GAUSSIAN"
    val mosaic: Boolean get() = effect == "MOSAIC"
    val colour: Boolean get() = effect == "COLOR_TINT"
    val backgroundBlur: Boolean get() = effect == "BACKGROUND_BLUR"

    val activeEffectCount: Int
        get() = listOf(gaussian, mosaic, colour).count { it }
}
