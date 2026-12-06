package dev.gio.androidfakerxposed

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.gio.androidfakerxposed.ui.*
import dev.gio.androidfakerxposed.ui.backgrounds.BackgroundType
import kotlin.math.roundToInt

private val THEMES = listOf("system", "light", "dark")

/** One card on the Settings tab, and the page it opens. After Redmagic Tools' settings categories. */
internal enum class SettingsCategory(
    val title: String,
    val glyph: String,
    val group: String,
    val shape: Cookie,
    val tertiary: Boolean = false,
    val wide: Boolean = false,
) {
    THEME("Theme and color", Glyphs.PALETTE, "Look", Cookie.FLOWER, wide = true),
    BAR("Bar and glass", Glyphs.DOCKED_BAR, "Look", Cookie.COOKIE_9),
    BACKGROUND("Background and cards", Glyphs.BACKGROUND, "Look", Cookie.SOFT_BURST, tertiary = true),
    MOTION("Motion", Glyphs.MOTION, "Feel", Cookie.SUNNY),
    SOUNDS("Sounds and vibration", Glyphs.VOLUME, "Feel", Cookie.COOKIE_12, tertiary = true),
    ABOUT("About and credits", Glyphs.INFO, "App", Cookie.COOKIE_4);

    /** What the category is set to right now, in a few words. */
    fun status(ui: UiSettings): String = when (this) {
        THEME -> "${themeLabel(ui)} · ${colorLabel(ui)}"
        BAR -> {
            val bar = if (ui.dockedBar) "Docked bar" else "Floating bar"
            if (ui.glassBar && isGlassBlurSupported()) "$bar, glass" else bar
        }
        BACKGROUND -> background(ui).let { if (it == BackgroundType.NONE) "No animation" else "${it.displayName} animation" }
        MOTION -> "${ui.motion.label}, intro ${if (ui.startupAnimation) "on" else "off"}"
        SOUNDS -> "${soundLabel(ui)}, vibration ${if (ui.haptics) "on" else "off"}"
        ABOUT -> "Version ${BuildConfig.VERSION_NAME}"
    }

    companion object {
        fun of(name: String) = entries.firstOrNull { it.name == name }
    }
}

private fun themeLabel(ui: UiSettings) = when (ui.theme) {
    "light" -> "Light"
    "dark" -> "Dark"
    else -> "System"
}

private fun colorLabel(ui: UiSettings) = when {
    ui.dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> "dynamic color"
    ui.customColor != null -> hex(ui.customColor)
    else -> "default color"
}

private fun soundLabel(ui: UiSettings) = if (ui.sounds) ui.soundPreset.label else "Muted"

private fun background(ui: UiSettings) =
    BackgroundType.entries.firstOrNull { it.name == ui.background } ?: BackgroundType.CIRCLES

/** The Settings tab: a summary of the setup, and a card for each category. */
@Composable
internal fun SettingsTab(m: AppModel, padding: PaddingValues, open: (SettingsCategory) -> Unit) {
    val ui = m.ui
    Page(padding) {
        item { PageTitle("Settings") }
        item {
            ChipRow {
                Chip(Glyphs.CONTRAST, themeLabel(ui))
                Chip(Glyphs.VOLUME, soundLabel(ui))
                Chip(Glyphs.MOTION, ui.motion.label)
            }
        }
        item {
            CardGrid(
                SettingsCategory.entries.map { category ->
                    CardItem(
                        category.glyph,
                        category.title,
                        category.status(ui),
                        size = if (category.wide) CardSize.WIDE else CardSize.HALF,
                        onClick = { open(category) },
                        key = category.name,
                        group = category.group,
                        shape = category.shape,
                        tertiary = category.tertiary,
                    )
                }
            )
        }
    }
}

/** One category's settings, opened from its card. */
@Composable
internal fun SettingsPage(m: AppModel, category: SettingsCategory, padding: PaddingValues) {
    Page(padding) {
        item { PageTitle(category.title) }
        item {
            Column {
                when (category) {
                    SettingsCategory.THEME -> ThemeSettings(m)
                    SettingsCategory.BAR -> BarSettings(m)
                    SettingsCategory.BACKGROUND -> BackgroundSettings(m)
                    SettingsCategory.MOTION -> MotionSettings(m)
                    SettingsCategory.SOUNDS -> SoundSettings(m)
                    SettingsCategory.ABOUT -> AboutPage()
                }
            }
        }
    }
}

@Composable
private fun ThemeSettings(m: AppModel) {
    val c = MaterialTheme.colorScheme
    val ui = m.ui
    val set: (UiSettings) -> Unit = m::updateUi
    val dark = Faker.extras.dark
    var palette by remember { mutableStateOf(false) }
    val api31 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val dynamicOn = ui.dynamic && api31

    SettingsBlock("Theme mode", Glyphs.CONTRAST, rowShape(0, 1)) {
        val choices = listOf(Choice("System", Glyphs.CONTRAST), Choice("Light", Glyphs.SUN), Choice("Dark", Glyphs.MOON))
        ChoiceGroup(choices, THEMES.indexOf(ui.theme).coerceAtLeast(0), { set(ui.copy(theme = THEMES[it])) })
        Caption("System uses your phone's light or dark setting.", Modifier.padding(top = 4.dp))
    }
    SettingsHeader("Color")
    SwitchRow(
        "Dynamic Color",
        if (api31) "Select colors dynamically" else "Needs Android 12 or newer.",
        Glyphs.CONTRAST,
        rowShape(0, 3),
        checked = dynamicOn,
        enabled = api31,
    ) { set(ui.copy(dynamic = it)) }
    val swatch = ui.customColor?.let { Color(it) } ?: c.primary
    SettingRow(
        "Color Palette",
        rowShape(1, 3),
        Modifier.alpha(if (dynamicOn) 0.38f else 1f),
        glyph = Glyphs.PALETTE,
        supporting = when {
            dynamicOn -> "Overridden by Dynamic Color"
            ui.customColor == null -> "Customize primary color"
            else -> "Customize primary color · ${hex(ui.customColor)}"
        },
        trailing = {
            Box(
                Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(swatch)
                    .border(1.dp, c.outlineVariant, CircleShape)
            )
        },
        onClick = if (dynamicOn) null else { { palette = true } },
    )
    SwitchRow(
        "Pure black",
        if (dark) "Use black backgrounds in dark mode." else "Needs dark mode to be active.",
        Glyphs.PURE_BLACK,
        rowShape(2, 3),
        checked = ui.pureBlack,
        enabled = dark,
    ) { set(ui.copy(pureBlack = it)) }

    if (palette) {
        ColorPaletteDrawer(
            ui,
            dark,
            onApply = { color, style ->
                set(ui.copy(customColor = color, paletteStyle = style))
                palette = false
            },
            dismiss = { palette = false },
        )
    }
}

@Composable
private fun BarSettings(m: AppModel) {
    val ui = m.ui
    val set: (UiSettings) -> Unit = m::updateUi
    val glassSupported = isGlassBlurSupported()

    SettingsHeader("Bottom bar")
    SwitchRow(
        "Docked navigation bar",
        "Full-width bar with a Settings tab",
        Glyphs.DOCKED_BAR,
        rowShape(0, 4),
        checked = ui.dockedBar,
    ) { set(ui.copy(dockedBar = it)) }
    SwitchRow(
        "Liquid glass bottom bar",
        if (glassSupported) "Blur what's behind the bottom bar and Settings button." else "Needs Android 13 or newer.",
        Glyphs.BLUR,
        rowShape(1, 4),
        checked = ui.glassBar && glassSupported,
        enabled = glassSupported,
    ) { set(ui.copy(glassBar = it)) }
    SwitchRow(
        "Edge blur",
        "Blur content under the top edge and the bottom bar.",
        Glyphs.BLUR,
        rowShape(2, 4),
        checked = ui.edgeBlur,
    ) { set(ui.copy(edgeBlur = it)) }
    GlassPlayground(ui.glass, rowShape(3, 4)) { set(ui.copy(glass = it)) }
}

@Composable
private fun BackgroundSettings(m: AppModel) {
    val c = MaterialTheme.colorScheme
    val ui = m.ui
    val set: (UiSettings) -> Unit = m::updateUi
    val api31 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    SettingsBlock("Background animation", Glyphs.BACKGROUND, rowShape(0, 1)) {
        BackgroundPicker(BackgroundType.entries, background(ui)) { set(ui.copy(background = it.name)) }
        Caption("Shown behind the cards.", Modifier.padding(top = 4.dp))
    }
    SettingsHeader("Cards")
    SettingsBlock("Card blur", Glyphs.BLUR, rowShape(0, 3)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (api31) "Blur the background behind cards. 0% means solid cards." else "Card blur needs Android 12 or newer.",
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = c.onSurfaceVariant,
            )
            Text(
                if (api31) percent(ui.cardBlur) else "Off",
                Modifier.padding(start = 12.dp),
                style = MaterialTheme.typography.labelLarge,
                color = c.primary,
            )
        }
        FakerSlider(ui.cardBlur, { set(ui.copy(cardBlur = it)) }, enabled = api31)
    }
    SwitchRow(
        "Connect cards",
        "Show each group of settings as one card.",
        Glyphs.APP_LIST,
        rowShape(1, 3),
        checked = ui.connected,
    ) { set(ui.copy(connected = it)) }
    SwitchRow(
        "Colour every card",
        "Tint every card and settings row like the feature cards.",
        Glyphs.PALETTE,
        rowShape(2, 3),
        checked = ui.tinted,
    ) { set(ui.copy(tinted = it)) }
}

@Composable
private fun MotionSettings(m: AppModel) {
    val ui = m.ui
    val set: (UiSettings) -> Unit = m::updateUi
    SettingsBlock("Motion intensity", Glyphs.MOTION, rowShape(0, 2)) {
        ChoiceGroup(
            Motion.entries.map { Choice(it.label, it.glyph) },
            ui.motion.ordinal,
            { set(ui.copy(motion = Motion.entries[it])) },
        )
        Caption(
            "How much cards, buttons and pages bounce. Turned off when Android's Remove animations setting is on.",
            Modifier.padding(top = 4.dp),
        )
    }
    SwitchRow(
        "Startup animation",
        "Play the logo intro when the app opens. Tap to skip.",
        Glyphs.MOTION,
        rowShape(1, 2),
        checked = ui.startupAnimation,
    ) { set(ui.copy(startupAnimation = it)) }
}

@Composable
private fun SoundSettings(m: AppModel) {
    val ui = m.ui
    val set: (UiSettings) -> Unit = m::updateUi
    SwitchRow(
        "Interface sounds",
        "Play sounds for taps, switches, sliders and tabs. Follows media volume.",
        Glyphs.VOLUME,
        rowShape(0, 2),
        checked = ui.sounds,
    ) { set(ui.copy(sounds = it)) }
    SettingsBlock("Sound style", Glyphs.PALETTE, rowShape(1, 2), Modifier.alpha(if (ui.sounds) 1f else 0.38f)) {
        SoundStyles(ui.soundPreset, enabled = ui.sounds) { m.updateUi(ui.copy(soundPreset = it), previewSound = true) }
        Caption("Tap a style to hear it.", Modifier.padding(top = 8.dp))
    }
    SettingsHeader("Vibration")
    SwitchRow(
        "Touch vibration",
        "Light vibration for taps, switches, sliders and tabs. Needs Android's touch feedback on.",
        Glyphs.VIBRATE,
        rowShape(0, 1),
        checked = ui.haptics,
    ) { set(ui.copy(haptics = it)) }
}

/** The eight presets, four to a row. Picking one plays its success sound once it has loaded. */
@Composable
private fun SoundStyles(selected: SoundPreset, enabled: Boolean, onSelect: (SoundPreset) -> Unit) {
    val c = MaterialTheme.colorScheme
    val view = LocalView.current
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SoundPreset.entries.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { preset ->
                    val on = preset == selected
                    val fill by animateColorAsState(if (on) c.primary else c.surfaceContainerHighest, label = "soundFill")
                    val ink by animateColorAsState(if (on) c.onPrimary else c.onSurface, label = "soundInk")
                    Box(
                        Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(fill)
                            .clickable(enabled = enabled) {
                                UiHaptics.perform(view, UiHaptics.Kind.TAP)
                                onSelect(preset)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            preset.label,
                            Modifier.padding(horizontal = 4.dp),
                            color = ink,
                            fontSize = 13.sp,
                            fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutPage() {
    SettingRow(
        "AndroidFakerXposed",
        rowShape(0, 2),
        glyph = Glyphs.INFO,
        supporting = "Version ${BuildConfig.VERSION_NAME}",
    )
    SettingRow(
        "Licence",
        rowShape(1, 2),
        glyph = Glyphs.LICENCE,
        supporting = "GNU General Public License v3.0",
    )
    SettingsHeader("Credits")
    val credits = listOf(
        "Redmagic Tools" to "The look, the glass bars, sounds and settings",
        "Morphe Manager" to "Background animations and the drawer",
        "NPatch" to "The floating glass bar",
        "Bus-tracker" to "The docked bar",
        "Essentials" to "Edge blur and the back bar",
        "YukiSU" to "Motion intensity presets",
        "Backdrop by Kyant" to "Blur and refraction",
        "Font Awesome Free" to "Icons",
    )
    credits.forEachIndexed { i, (name, what) ->
        SettingRow(name, rowShape(i, credits.size), glyph = Glyphs.HEART, supporting = what)
    }
}

/** A row with a switch; tapping the row flips it too. Dimmed and inert while [enabled] is false. */
@Composable
private fun SwitchRow(
    title: String,
    supporting: String,
    glyph: String,
    shape: Shape,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    val view = LocalView.current
    SettingRow(
        title,
        shape,
        Modifier.alpha(if (enabled) 1f else 0.38f),
        supporting = supporting,
        glyph = glyph,
        trailing = { FakerSwitch(checked, onChange, glyph = glyph, enabled = enabled) },
        onClick = if (enabled) {
            {
                onChange(!checked)
                Feedback.toggle(view, !checked)
            }
        } else {
            null
        },
        clickFeedback = false,
    )
}

/** Live editor for the bars' glass material. */
@Composable
private fun GlassPlayground(effects: GlassEffects, shape: Shape, update: (GlassEffects) -> Unit) {
    val c = MaterialTheme.colorScheme
    val view = LocalView.current
    fun dp(v: Float) = "${v.roundToInt()} dp"

    @Composable
    fun slider(name: String, value: Float, max: Float, label: String, write: (Float) -> GlassEffects) {
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = c.onSurface)
            Text(label, style = MaterialTheme.typography.labelLarge, color = c.primary)
        }
        FakerSlider(value / max, { update(write(it * max)) })
    }

    @Composable
    fun toggle(name: String, on: Boolean, detail: String? = null, write: (Boolean) -> GlassEffects) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .clickable {
                    update(write(!on))
                    Feedback.toggle(view, !on)
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(name, style = MaterialTheme.typography.bodyLarge, color = c.onSurface)
                if (detail != null) Caption(detail)
            }
            FakerSwitch(on, { update(write(it)) })
        }
    }

    SettingsBlock("Glass playground", Glyphs.GLASS, shape) {
        Caption("Changes apply to the bars right away.")
        Text(
            "Material",
            Modifier.padding(top = 16.dp, bottom = 4.dp),
            style = MaterialTheme.typography.titleSmall,
            color = c.primary,
        )
        slider("Blur", effects.blurRadiusDp, GlassEffects.MAX_BLUR_DP, dp(effects.blurRadiusDp)) {
            effects.copy(blurRadiusDp = it)
        }
        slider(
            "Refraction height",
            effects.refractionHeightDp,
            GlassEffects.MAX_REFRACTION_HEIGHT_DP,
            dp(effects.refractionHeightDp),
        ) { effects.copy(refractionHeightDp = it) }
        slider(
            "Refraction amount",
            effects.refractionAmountDp,
            GlassEffects.MAX_REFRACTION_AMOUNT_DP,
            dp(effects.refractionAmountDp),
        ) { effects.copy(refractionAmountDp = it) }
        slider("Tint", effects.tintAlpha, GlassEffects.MAX_TINT, percent(effects.tintAlpha)) {
            effects.copy(tintAlpha = it)
        }
        // Under the slider it goes with: this says what colour the tint is, that one how much of it.
        toggle(
            "Dynamic tint",
            effects.themedTint,
            "Colors the glass from your theme, so it follows Dynamic Color or the color you picked. " +
                "Tint sets how strong it is.",
        ) { effects.copy(themedTint = it) }
        slider(
            "Docked bar corner",
            effects.dockedCornerDp,
            GlassEffects.MAX_DOCKED_CORNER_DP,
            dp(effects.dockedCornerDp),
        ) { effects.copy(dockedCornerDp = it) }
        toggle("Dispersion", effects.dispersion) { effects.copy(dispersion = it) }
        toggle("Depth effect", effects.depthEffect) { effects.copy(depthEffect = it) }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
            FakerButton("Reset", { update(GlassEffects.DEFAULT) }, kind = ButtonKind.TEXT)
        }
    }
}
