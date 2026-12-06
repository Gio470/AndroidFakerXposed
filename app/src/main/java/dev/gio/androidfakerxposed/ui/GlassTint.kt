/* Ported from Redmagic Tools' GlassTint. */
package dev.gio.androidfakerxposed.ui

import android.annotation.SuppressLint
import com.google.android.material.color.utilities.Hct

/** The colour a pane of glass is washed with, and how opaque that wash is at a given Tint. */
@SuppressLint("RestrictedApi")
internal object GlassTint {
    /** The bars and the Settings button: from near-clear to near-solid. */
    private const val BAR_MIN_ALPHA = 0.04f
    private const val BAR_MAX_ALPHA = 0.78f

    /** Tone the neutral wash sits at, relative to the surface it is drawn over. */
    private const val DARK_LIFT = 16.0
    private const val DARK_CEILING = 34.0
    private const val LIGHT_DROP = 11.0
    private const val LIGHT_FLOOR = 78.0

    /**
     * The same for a wash in the theme's colour. Further from the surface than the neutral wash, since a
     * colour only reads as one with some light in it: at the neutral tone a dark theme's blue is navy, and
     * through glass at an ordinary Tint that is black.
     */
    private const val THEMED_DARK_LIFT = 30.0
    private const val THEMED_DARK_CEILING = 40.0
    private const val THEMED_LIGHT_DROP = 16.0
    private const val THEMED_LIGHT_FLOOR = 78.0

    /** More saturated than the accent, since most of it is lost to being see-through, but in proportion to it. */
    private const val THEMED_CHROMA_GAIN = 1.4
    private const val THEMED_CHROMA_MAX = 64.0

    /** Bends the slider's travel toward the clear end, where the defaults live. */
    private const val CURVE = 1.35

    // Hct round-trips are not free and onDrawSurface runs every frame, so the last answers are kept.
    private var cachedKey = 0L
    private var cachedWash = 0
    private var themedKey = 0L
    private var themedLight = false
    private var themedWash = 0

    /** The opaque neutral colour to wash a pane over [surface] with. */
    @Synchronized
    fun wash(surface: Int, isLight: Boolean): Int {
        val key = (surface.toLong() shl 1) or (if (isLight) 1L else 0L)
        if (key == cachedKey && cachedWash != 0) return cachedWash
        val hct = Hct.fromInt(surface)
        val tone = if (isLight) {
            (hct.tone - LIGHT_DROP).coerceAtLeast(LIGHT_FLOOR)
        } else {
            (hct.tone + DARK_LIFT).coerceAtMost(DARK_CEILING)
        }
        val result = Hct.from(hct.hue, hct.chroma, tone).toInt()
        cachedKey = key
        cachedWash = result
        return result
    }

    /** The opaque colour to wash a pane with in the theme's colour: [accent]'s hue at a tone that sits over [surface]. */
    @Synchronized
    fun themedWash(surface: Int, accent: Int, isLight: Boolean): Int {
        val key = (surface.toLong() shl 32) or (accent.toLong() and 0xFFFFFFFFL)
        if (key == themedKey && isLight == themedLight && themedWash != 0) return themedWash
        val from = Hct.fromInt(accent)
        val under = Hct.fromInt(surface)
        val tone = if (isLight) {
            (under.tone - THEMED_LIGHT_DROP).coerceAtLeast(THEMED_LIGHT_FLOOR)
        } else {
            (under.tone + THEMED_DARK_LIFT).coerceAtMost(THEMED_DARK_CEILING)
        }
        val chroma = (from.chroma * THEMED_CHROMA_GAIN).coerceAtMost(THEMED_CHROMA_MAX)
        val result = Hct.from(from.hue, chroma, tone).toInt()
        themedKey = key
        themedLight = isLight
        themedWash = result
        return result
    }

    /** Maps the stored Tint (0..[GlassEffects.MAX_TINT]) onto [minAlpha]..[maxAlpha] along [CURVE]. */
    fun alphaFor(tint: Float, minAlpha: Float, maxAlpha: Float): Float {
        val fraction = (tint / GlassEffects.MAX_TINT).coerceIn(0f, 1f)
        return minAlpha + Math.pow(fraction.toDouble(), CURVE).toFloat() * (maxAlpha - minAlpha)
    }

    /** The wash for a bar or the Settings button as one ARGB colour; in the theme's colour when given its [accent]. */
    fun bar(surface: Int, isLight: Boolean, tint: Float, accent: Int? = null): Int {
        val alpha = (alphaFor(tint, BAR_MIN_ALPHA, BAR_MAX_ALPHA) * 255f).toInt().coerceIn(0, 255)
        val colour = if (accent != null) themedWash(surface, accent, isLight) else wash(surface, isLight)
        return (alpha shl 24) or (colour and 0x00FFFFFF)
    }
}
