package org.fossify.messages.helpers

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import org.fossify.commons.extensions.getProperBackgroundColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.messages.extensions.config

/**
 * The app's two looks, picked under Settings > Theme:
 * - Graphite: a near-black ground, softly raised surfaces and one accent colour.
 * - Yellow on black: Simple Keyboard's yellow on black theme, with yellow text and outlines on
 *   black and solid yellow for your own bubbles and buttons.
 * Surfaces are derived from the current colours so the look still holds if the user
 * picks other colours under Customize colors.
 */
object Graphite {
    const val BACKGROUND = 0xFF0E1014.toInt()
    const val TEXT = 0xFFECEEF2.toInt()
    const val ACCENT = 0xFFFFD60A.toInt()
    const val DRAFT = 0xFFFF9F7A.toInt()

    const val YELLOW_BACKGROUND = 0xFF000000.toInt()
    const val YELLOW_TEXT = 0xFFFFFF00.toInt()
    const val YELLOW_ACCENT = 0xFFFFFF00.toInt()

    /** Switches the app to the Graphite colours the first time it runs (later changes under Customize colors stay). */
    fun applyOnce(context: Context) {
        val config = context.config
        if (config.graphiteThemeApplied) return
        setColors(context, BACKGROUND, TEXT, ACCENT)
        config.graphiteThemeApplied = true
    }

    /** Switches to [theme] ([APP_THEME_GRAPHITE] or [APP_THEME_YELLOW_ON_BLACK]) and sets its colours. */
    fun applyTheme(context: Context, theme: Int) {
        context.config.appTheme = theme
        if (theme == APP_THEME_YELLOW_ON_BLACK) {
            setColors(context, YELLOW_BACKGROUND, YELLOW_TEXT, YELLOW_ACCENT)
        } else {
            setColors(context, BACKGROUND, TEXT, ACCENT)
        }
    }

    private fun setColors(context: Context, background: Int, text: Int, accent: Int) {
        val config = context.config
        config.isSystemThemeEnabled = false
        config.backgroundColor = background
        config.textColor = text
        config.primaryColor = accent
        config.accentColor = accent
        config.customBackgroundColor = background
        config.customTextColor = text
        config.customPrimaryColor = accent
        config.customAccentColor = accent
    }

    fun isYellowOnBlack(context: Context) = context.config.appTheme == APP_THEME_YELLOW_ON_BLACK

    /** Mixes [color] towards white (on dark grounds) or black (on light ones) by [amount]. */
    fun raise(color: Int, amount: Float): Int {
        val dark = (Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114) / 1000 < 128
        val target = if (dark) 255 else 0
        fun mix(c: Int) = (c + (target - c) * amount).toInt().coerceIn(0, 255)
        return Color.rgb(mix(Color.red(color)), mix(Color.green(color)), mix(Color.blue(color)))
    }

    /** Cards, the search field and pinned rows. */
    fun surface(context: Context) = raise(context.getProperBackgroundColor(), 0.045f)

    /** Received bubbles and the composer field in Graphite. */
    fun raised(context: Context) = raise(context.getProperBackgroundColor(), 0.08f)

    /** Received bubbles and the composer field: raised in Graphite, plain background (outlined) in yellow on black. */
    fun field(context: Context) =
        if (isYellowOnBlack(context)) context.getProperBackgroundColor() else raised(context)

    /** Accent for the send-delay bar. */
    fun accent(context: Context) = if (isYellowOnBlack(context)) YELLOW_ACCENT else ACCENT

    fun dp(context: Context, value: Float) = value * context.resources.displayMetrics.density

    fun rounded(color: Int, radius: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
    }

    /**
     * Outlines a shape in yellow on black: the text colour, like the keyboard's key outlines.
     * Graphite has no outlines, so this does nothing there.
     */
    fun GradientDrawable.outlined(context: Context) = apply {
        if (isYellowOnBlack(context)) setStroke(dp(context, 1.5f).toInt(), context.getProperTextColor())
    }
}
