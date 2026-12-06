package dev.gio.androidfakerxposed.ui

import android.animation.ValueAnimator
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import org.json.JSONObject

/** Tunable glass material parameters. */
@Immutable
data class GlassEffects(
    val blurRadiusDp: Float = 4f,
    val refractionHeightDp: Float = 24f,
    val refractionAmountDp: Float = 24f,
    val tintAlpha: Float = 0.22f,
    /** Dynamic tint: the wash takes the theme's colour instead of a neutral lifted off the surface. */
    val themedTint: Boolean = true,
    val dispersion: Boolean = false,
    val depthEffect: Boolean = true,
    val dockedCornerDp: Float = 22f,
) {
    companion object {
        val DEFAULT = GlassEffects()
        const val MAX_BLUR_DP = 24f
        const val MAX_REFRACTION_HEIGHT_DP = 48f
        const val MAX_REFRACTION_AMOUNT_DP = 64f
        const val MAX_TINT = 0.6f
        const val MAX_DOCKED_CORNER_DP = 40f
    }
}

/** How much cards, buttons and pages bounce. */
enum class Motion(val label: String, val glyph: String) {
    OFF("Off", Glyphs.MINUS),
    SOFT("Soft", Glyphs.FEATHER),
    Q_BOUNCY("Q-bouncy", Glyphs.BOUNCE),
}

/** How the seed colour becomes a palette. AUTO is tonal for the wallpaper, vibrant for a picked colour. */
enum class PaletteStyle(val label: String) {
    AUTO("Auto"),
    TONAL_SPOT("Tonal"),
    VIBRANT("Vibrant"),
    EXPRESSIVE("Expressive"),
    RAINBOW("Rainbow"),
    FRUIT_SALAD("Fruit"),
    NEUTRAL("Neutral"),
    MONOCHROME("Mono"),
}

/** Every appearance setting, with its default. */
@Immutable
data class UiSettings(
    val theme: String = "system",
    val dynamic: Boolean = true,
    val customColor: Int? = null,
    val paletteStyle: PaletteStyle = PaletteStyle.AUTO,
    val pureBlack: Boolean = false,
    val glassBar: Boolean = true,
    val edgeBlur: Boolean = true,
    val dockedBar: Boolean = true,
    val glass: GlassEffects = GlassEffects.DEFAULT,
    val background: String = "CIRCLES",
    val cardBlur: Float = 0.25f,
    val connected: Boolean = true,
    val tinted: Boolean = true,
    val motion: Motion = Motion.Q_BOUNCY,
    val startupAnimation: Boolean = true,
    val sounds: Boolean = true,
    val soundPreset: SoundPreset = SoundPreset.BUBBLE,
    val haptics: Boolean = true,
) {
    /** [motion], or OFF while Android's "Remove animations" is on. */
    val effectiveMotion: Motion get() = if (ValueAnimator.areAnimatorsEnabled()) motion else Motion.OFF

    fun encode(): String = JSONObject()
        .put("theme", theme)
        .put("dynamic", dynamic)
        .put("customColor", customColor ?: 0)
        .put("paletteStyle", paletteStyle.name)
        .put("pureBlack", pureBlack)
        .put("glassBar", glassBar)
        .put("edgeBlur", edgeBlur)
        .put("dockedBar", dockedBar)
        .put("glassBlur", glass.blurRadiusDp.toDouble())
        .put("refractionHeight", glass.refractionHeightDp.toDouble())
        .put("refractionAmount", glass.refractionAmountDp.toDouble())
        .put("tint", glass.tintAlpha.toDouble())
        .put("themedTint", glass.themedTint)
        .put("dispersion", glass.dispersion)
        .put("depth", glass.depthEffect)
        .put("dockedCorner", glass.dockedCornerDp.toDouble())
        .put("background", background)
        .put("cardBlur", cardBlur.toDouble())
        .put("connected", connected)
        .put("tinted", tinted)
        .put("motion", motion.name)
        .put("startupAnimation", startupAnimation)
        .put("sounds", sounds)
        .put("soundPreset", soundPreset.name)
        .put("haptics", haptics)
        .toString()

    companion object {
        /** Reads stored settings; anything missing or invalid keeps its default. */
        fun decode(text: String?): UiSettings {
            val d = UiSettings()
            val j = runCatching { JSONObject(text ?: return d) }.getOrElse { return d }
            fun f(key: String, fallback: Float, max: Float) =
                j.optDouble(key, fallback.toDouble()).toFloat().coerceIn(0f, max)
            return UiSettings(
                theme = j.optString("theme", d.theme).takeIf { it in setOf("system", "light", "dark") } ?: d.theme,
                dynamic = j.optBoolean("dynamic", d.dynamic),
                customColor = j.optInt("customColor", 0).takeIf { it != 0 },
                paletteStyle = PaletteStyle.entries.firstOrNull { it.name == j.optString("paletteStyle") }
                    ?: d.paletteStyle,
                pureBlack = j.optBoolean("pureBlack", d.pureBlack),
                glassBar = j.optBoolean("glassBar", d.glassBar),
                edgeBlur = j.optBoolean("edgeBlur", d.edgeBlur),
                dockedBar = j.optBoolean("dockedBar", d.dockedBar),
                glass = GlassEffects(
                    f("glassBlur", d.glass.blurRadiusDp, GlassEffects.MAX_BLUR_DP),
                    f("refractionHeight", d.glass.refractionHeightDp, GlassEffects.MAX_REFRACTION_HEIGHT_DP),
                    f("refractionAmount", d.glass.refractionAmountDp, GlassEffects.MAX_REFRACTION_AMOUNT_DP),
                    f("tint", d.glass.tintAlpha, GlassEffects.MAX_TINT),
                    j.optBoolean("themedTint", d.glass.themedTint),
                    j.optBoolean("dispersion", d.glass.dispersion),
                    j.optBoolean("depth", d.glass.depthEffect),
                    f("dockedCorner", d.glass.dockedCornerDp, GlassEffects.MAX_DOCKED_CORNER_DP),
                ),
                background = j.optString("background", d.background),
                cardBlur = f("cardBlur", d.cardBlur, 1f),
                connected = j.optBoolean("connected", d.connected),
                tinted = j.optBoolean("tinted", d.tinted),
                motion = Motion.entries.firstOrNull { it.name == j.optString("motion") } ?: d.motion,
                startupAnimation = j.optBoolean("startupAnimation", d.startupAnimation),
                sounds = j.optBoolean("sounds", d.sounds),
                soundPreset = SoundPreset.entries.firstOrNull { it.name == j.optString("soundPreset") }
                    ?: d.soundPreset,
                haptics = j.optBoolean("haptics", d.haptics),
            )
        }
    }
}

internal val LocalUi = staticCompositionLocalOf { UiSettings() }
