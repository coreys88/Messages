package org.fossify.messages.helpers

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.messages.extensions.config

/**
 * The Graphite look: a near-black ground, softly raised surfaces and one accent colour.
 * Surfaces are derived from the current background so the look still holds if the user
 * picks other colours under Customize colors.
 */
object Graphite {
    const val BACKGROUND = 0xFF0E1014.toInt()
    const val TEXT = 0xFFECEEF2.toInt()
    const val ACCENT = 0xFFFFD60A.toInt()
    const val DRAFT = 0xFFFF9F7A.toInt()

    /** Switches the app to the Graphite colours the first time this version runs. */
    fun applyOnce(context: Context) {
        val config = context.config
        if (config.graphiteThemeApplied) return
        config.isSystemThemeEnabled = false
        config.backgroundColor = BACKGROUND
        config.textColor = TEXT
        config.primaryColor = ACCENT
        config.accentColor = ACCENT
        config.customBackgroundColor = BACKGROUND
        config.customTextColor = TEXT
        config.customPrimaryColor = ACCENT
        config.customAccentColor = ACCENT
        config.graphiteThemeApplied = true
    }

    /** Mixes [color] towards white (on dark grounds) or black (on light ones) by [amount]. */
    fun raise(color: Int, amount: Float): Int {
        val dark = (Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114) / 1000 < 128
        val target = if (dark) 255 else 0
        fun mix(c: Int) = (c + (target - c) * amount).toInt().coerceIn(0, 255)
        return Color.rgb(mix(Color.red(color)), mix(Color.green(color)), mix(Color.blue(color)))
    }

    /** Cards, the search field and pinned rows. */
    fun surface(context: Context) = raise(context.getProperBackgroundColor(), 0.045f)

    /** Received bubbles and the composer field. */
    fun raised(context: Context) = raise(context.getProperBackgroundColor(), 0.08f)

    fun dp(context: Context, value: Float) = value * context.resources.displayMetrics.density

    fun rounded(color: Int, radius: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
    }
}
