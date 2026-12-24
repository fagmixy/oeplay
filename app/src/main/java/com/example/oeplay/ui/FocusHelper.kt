package com.example.oeplay.ui

import android.view.View

/**
 * Lightweight D-Pad focus zoom effect tuned for Android TV remotes without blur shaders.
 */
fun View.applyTvFocusScale(scale: Float = 1.05f, onFocusChangedExtra: ((Boolean) -> Unit)? = null) {
    setOnFocusChangeListener { v, hasFocus ->
        val target = if (hasFocus) scale else 1.0f
        v.animate()
            .scaleX(target)
            .scaleY(target)
            .setDuration(130L)
            .start()
        onFocusChangedExtra?.invoke(hasFocus)
    }
}
