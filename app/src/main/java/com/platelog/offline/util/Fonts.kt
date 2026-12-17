package com.platelog.offline.util

import android.content.Context
import android.graphics.Typeface

/**
 * Loads Vazirmatn (SIL OFL) from assets/fonts when present (the CI build downloads it);
 * otherwise falls back to the system font, which on Android ships Arabic-script coverage
 * with correct shaping.
 */
object Fonts {
    @Volatile private var regular: Typeface? = null
    @Volatile private var bold: Typeface? = null
    @Volatile private var loaded = false

    private fun ensure(ctx: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            regular = tryLoad(ctx, "fonts/Vazirmatn-Regular.ttf")
            bold = tryLoad(ctx, "fonts/Vazirmatn-Bold.ttf") ?: regular
            loaded = true
        }
    }

    private fun tryLoad(ctx: Context, path: String): Typeface? = try {
        Typeface.createFromAsset(ctx.assets, path)
    } catch (_: Exception) {
        null
    }

    fun regular(ctx: Context): Typeface { ensure(ctx); return regular ?: Typeface.DEFAULT }
    fun bold(ctx: Context): Typeface { ensure(ctx); return bold ?: Typeface.DEFAULT_BOLD }
    fun hasCustom(ctx: Context): Boolean { ensure(ctx); return regular != null }
}
