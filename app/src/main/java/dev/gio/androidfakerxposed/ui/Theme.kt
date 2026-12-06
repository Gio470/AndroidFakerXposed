package dev.gio.androidfakerxposed.ui

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.android.material.color.utilities.DynamicColor
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.MaterialDynamicColors
import com.google.android.material.color.utilities.DynamicScheme
import com.google.android.material.color.utilities.SchemeExpressive
import com.google.android.material.color.utilities.SchemeFruitSalad
import com.google.android.material.color.utilities.SchemeMonochrome
import com.google.android.material.color.utilities.SchemeNeutral
import com.google.android.material.color.utilities.SchemeRainbow
import com.google.android.material.color.utilities.SchemeTonalSpot
import com.google.android.material.color.utilities.SchemeVibrant
import dev.gio.androidfakerxposed.R

/** Material colour scheme generated from one seed colour. */
@SuppressLint("RestrictedApi")
internal object Palette {
    const val DEFAULT_SEED = 0xFF3F5A7D.toInt()

    /** Wallpaper accent when dynamic colour is on (Android 12+), else the picked colour or the default. */
    fun seed(context: Context, ui: UiSettings): Int {
        if (ui.dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val system = runCatching {
                ContextCompat.getColor(context, android.R.color.system_accent1_500)
            }.getOrNull()
            if (system != null && android.graphics.Color.alpha(system) != 0) return system
        }
        return ui.customColor ?: DEFAULT_SEED
    }

    /** AUTO keeps a wallpaper colour muted and a hand-picked colour at its own saturation. */
    fun style(ui: UiSettings): PaletteStyle {
        val wallpaper = ui.dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        return when {
            ui.paletteStyle != PaletteStyle.AUTO -> ui.paletteStyle
            !wallpaper && ui.customColor != null -> PaletteStyle.VIBRANT
            else -> PaletteStyle.TONAL_SPOT
        }
    }

    private fun dynamicScheme(seed: Int, dark: Boolean, style: PaletteStyle): DynamicScheme {
        val hct = Hct.fromInt(seed)
        return when (style) {
            PaletteStyle.VIBRANT -> SchemeVibrant(hct, dark, 0.0)
            PaletteStyle.EXPRESSIVE -> SchemeExpressive(hct, dark, 0.0)
            PaletteStyle.RAINBOW -> SchemeRainbow(hct, dark, 0.0)
            PaletteStyle.FRUIT_SALAD -> SchemeFruitSalad(hct, dark, 0.0)
            PaletteStyle.NEUTRAL -> SchemeNeutral(hct, dark, 0.0)
            PaletteStyle.MONOCHROME -> SchemeMonochrome(hct, dark, 0.0)
            PaletteStyle.AUTO, PaletteStyle.TONAL_SPOT -> SchemeTonalSpot(hct, dark, 0.0)
        }
    }

    /** The accent [seed] would produce under [style], for previewing a choice before applying it. */
    fun previewPrimary(seed: Int, dark: Boolean, style: PaletteStyle): Color {
        val resolved = if (style == PaletteStyle.AUTO) PaletteStyle.VIBRANT else style
        return Color(MaterialDynamicColors().primary().getArgb(dynamicScheme(seed, dark, resolved)))
    }

    /** [pureBlack] swaps the dark surfaces for near-black steps; it never touches a light scheme. */
    fun scheme(
        seed: Int,
        dark: Boolean,
        style: PaletteStyle = PaletteStyle.TONAL_SPOT,
        pureBlack: Boolean = false,
    ): ColorScheme {
        val scheme = dynamicScheme(seed, dark, style)
        val roles = MaterialDynamicColors()
        fun c(role: DynamicColor) = Color(role.getArgb(scheme))
        val base = if (dark) darkColorScheme() else lightColorScheme()
        return base.copy(
            primary = c(roles.primary()), onPrimary = c(roles.onPrimary()),
            primaryContainer = c(roles.primaryContainer()), onPrimaryContainer = c(roles.onPrimaryContainer()),
            inversePrimary = c(roles.inversePrimary()),
            secondary = c(roles.secondary()), onSecondary = c(roles.onSecondary()),
            secondaryContainer = c(roles.secondaryContainer()), onSecondaryContainer = c(roles.onSecondaryContainer()),
            tertiary = c(roles.tertiary()), onTertiary = c(roles.onTertiary()),
            tertiaryContainer = c(roles.tertiaryContainer()), onTertiaryContainer = c(roles.onTertiaryContainer()),
            background = c(roles.surface()), onBackground = c(roles.onSurface()),
            surface = c(roles.surface()), onSurface = c(roles.onSurface()),
            surfaceVariant = c(roles.surfaceVariant()), onSurfaceVariant = c(roles.onSurfaceVariant()),
            surfaceTint = c(roles.primary()),
            inverseSurface = c(roles.inverseSurface()), inverseOnSurface = c(roles.inverseOnSurface()),
            error = c(roles.error()), onError = c(roles.onError()),
            errorContainer = c(roles.errorContainer()), onErrorContainer = c(roles.onErrorContainer()),
            outline = c(roles.outline()), outlineVariant = c(roles.outlineVariant()),
            surfaceBright = c(roles.surfaceBright()), surfaceDim = c(roles.surfaceDim()),
            surfaceContainerLowest = c(roles.surfaceContainerLowest()),
            surfaceContainerLow = c(roles.surfaceContainerLow()),
            surfaceContainer = c(roles.surfaceContainer()),
            surfaceContainerHigh = c(roles.surfaceContainerHigh()),
            surfaceContainerHighest = c(roles.surfaceContainerHighest()),
        ).let {
            if (!dark || !pureBlack) it else it.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceDim = Color.Black,
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(0xFF0A0A0A),
                surfaceContainer = Color(0xFF121212),
                surfaceContainerHigh = Color(0xFF1C1C1C),
                surfaceContainerHighest = Color(0xFF242424),
            )
        }
    }

    /** Primary with chroma floored at 72, used for the selected tab and the backgrounds. */
    fun vivid(primary: Color, dark: Boolean): Color {
        val hct = Hct.fromInt(primary.toArgb())
        return Color(Hct.from(hct.hue, maxOf(hct.chroma, 72.0), if (dark) 74.0 else 44.0).toInt())
    }
}

/** Colours the Material scheme has no role for. */
@Immutable
internal data class Extras(val dark: Boolean, val vivid: Color, val tinted: Color, val row: Color)

internal val LocalExtras = staticCompositionLocalOf {
    Extras(true, Color.Unspecified, Color.Unspecified, Color.Unspecified)
}

internal object Faker {
    val extras: Extras @Composable get() = LocalExtras.current
}

private fun style(size: Float, line: Float, tracking: Float, weight: Int) = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    fontWeight = FontWeight(weight),
)

internal val FakerType = Typography(
    headlineLarge = style(32f, 40f, 0f, 600),
    headlineSmall = style(24f, 32f, 0f, 600),
    titleLarge = style(22f, 28f, 0f, 600),
    titleMedium = style(16f, 24f, 0.1f, 600),
    titleSmall = style(14f, 20f, 0.1f, 500),
    bodyLarge = style(16f, 24f, 0.5f, 400),
    bodyMedium = style(14f, 20f, 0.25f, 400),
    bodySmall = style(12f, 16f, 0.4f, 400),
    labelLarge = style(14f, 20f, 0.1f, 500),
    labelMedium = style(12f, 16f, 0.5f, 500),
    labelSmall = style(11f, 16f, 0.5f, 500),
)

@Composable
internal fun FakerTheme(scheme: ColorScheme, ui: UiSettings, content: @Composable () -> Unit) {
    val dark = scheme.surface.luminance() < 0.5f
    val tinted = scheme.primaryContainer.copy(alpha = 0.7f).compositeOver(scheme.surfaceContainerHigh)
    val extras = Extras(
        dark = dark,
        vivid = Palette.vivid(scheme.primary, dark),
        tinted = tinted,
        // "Colour every card" gives rows and blocks the cards' tint.
        row = if (ui.tinted) tinted else scheme.surfaceContainerHigh,
    )
    androidx.compose.runtime.CompositionLocalProvider(LocalExtras provides extras, LocalUi provides ui) {
        MaterialTheme(colorScheme = scheme, typography = FakerType, content = content)
    }
}

internal val FaSolid = FontFamily(Font(R.font.fa_solid_900))

/** Font Awesome 6 Free Solid glyphs. */
internal object Glyphs {
    const val ID_CARD = "\uf2c2"
    const val APPS = "\uf00a"
    const val SETTINGS = "\uf013"
    const val MASK = "\uf6fa"
    const val IDENTITY = "\uf577"
    const val SIM = "\uf7c4"
    const val TOWER = "\ue585"
    const val WIFI = "\uf1eb"
    const val PHONE = "\uf3cf"
    const val SHUFFLE = "\uf074"
    const val CHEVRON = "\uf105"
    const val POWER = "\uf011"
    const val REBOOT = "\uf2f1"
    const val SEARCH = "\uf002"
    const val CLOSE = "\uf00d"
    const val SHIELD = "\uf3ed"
    const val CHECK = "\uf058"
    const val PALETTE = "\uf53f"
    const val CONTRAST = "\uf042"
    const val TRASH = "\uf1f8"
    const val SUN = "\uf185"
    const val MOON = "\uf186"
    const val BACK = "\uf060"
    const val LOGS = "\uf1da"
    const val HOME = "\uf015"
    const val TERMINAL = "\uf120"
    const val MODULE = "\uf12e"
    const val MINUS = "\uf068"
    const val FEATHER = "\uf52d"
    const val BOUNCE = "\uf434"
    const val DOCKED_BAR = "\uf0db"
    const val GLASS = "\uf5fd"
    const val PURE_BLACK = "\uf043"
    const val BLUR = "\uf03e"
    const val BACKGROUND = "\ue2ca"
    const val MOTION = "\uf83e"
    const val APP_LIST = "\uf009"
    const val WARNING = "\uf071"
    const val SYNC = "\uf021"
    const val VOLUME = "\uf028"
    const val VIBRATE = "\uf3cd"
    const val INFO = "\uf05a"
    const val LICENCE = "\uf24e"
    const val HEART = "\uf004"
}
