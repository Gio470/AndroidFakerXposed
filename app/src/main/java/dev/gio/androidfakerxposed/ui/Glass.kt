package dev.gio.androidfakerxposed.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import dev.gio.androidfakerxposed.ui.backgrounds.AnimatedBackground
import dev.gio.androidfakerxposed.ui.backgrounds.BackgroundType

internal class Tab(val label: String, val glyph: String)

/**
 * Page frame: animated background, content, optional blurred edges and the docked or floating bar.
 * The last of [tabs] is Settings: a tab of the docked bar, the round button beside the floating one.
 * Scrolling content folds the bar through [collapse]. Glass needs Android 13; card blur needs Android 12.
 */
@Composable
internal fun GlassScaffold(
    tabs: List<Tab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    collapse: BarCollapseState,
    back: (() -> Unit)? = null,
    backTitle: String = "",
    onBarExpand: () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val ui = LocalUi.current
    val extras = Faker.extras
    val glassSupported = isGlassBlurSupported()
    val barBlur = ui.glassBar && glassSupported
    val glass = if (glassSupported && (ui.glassBar || ui.edgeBlur)) rememberLayerBackdrop() else null
    val cards = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) rememberLayerBackdrop() else null
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val status = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // "Random" picks once per launch.
    val randomPick = remember { BackgroundType.RANDOMIZABLE.random() }
    val background = BackgroundType.entries.firstOrNull { it.name == ui.background } ?: BackgroundType.CIRCLES
    Box(Modifier.fillMaxSize().background(c.surface)) {
        Box(Modifier.fillMaxSize().then(if (glass != null) Modifier.layerBackdrop(glass) else Modifier)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (cards != null) Modifier.layerBackdrop(cards) else Modifier)
                    .background(c.surface)
            ) {
                // Backgrounds draw in primary, so swap in the vivid accent.
                MaterialTheme(colorScheme = c.copy(primary = extras.vivid)) {
                    AnimatedBackground(background, randomPick)
                }
            }
            CompositionLocalProvider(LocalCardBackdrop provides cards, LocalBarCollapse provides collapse) {
                content(PaddingValues(start = 16.dp, top = status + 32.dp, end = 16.dp, bottom = 96.dp + nav))
            }
        }
        if (ui.edgeBlur) {
            EdgeBlur(
                glass,
                c.surfaceContainerLow,
                top = true,
                height = max(48.dp, status + 16.dp),
                Modifier.align(Alignment.TopCenter),
            )
            EdgeBlur(
                glass,
                c.surfaceContainerLow,
                top = false,
                height = 130.dp + nav,
                Modifier.align(Alignment.BottomCenter),
            )
        }

        val settings = tabs.lastIndex
        // The bar keeps marking the last tab it showed while Settings is open.
        var lastBarTab by remember { mutableIntStateOf(0) }
        if (selected < settings) lastBarTab = selected
        val barTab by rememberUpdatedState(lastBarTab)
        val onSettingsNow by rememberUpdatedState(selected == settings)
        val select by rememberUpdatedState(onSelect)
        val goBack by rememberUpdatedState(back)
        GlassBars(
            tabs = remember(tabs) { tabs.dropLast(1).map { GlassBottomBarTab(it.glyph, it.label) } },
            selectedIndex = remember { { barTab } },
            onSelected = { select(it) },
            onSettings = { select(settings) },
            isOnSettings = remember { { onSettingsNow } },
            colors = GlassBottomBarColors(
                background = c.surface,
                container = c.surfaceContainerLow,
                accent = extras.vivid,
                onSurface = c.onSurface,
                onSurfaceVariant = c.onSurfaceVariant,
                isLightTheme = !extras.dark,
                tintSource = c.primary,
            ),
            backdrop = glass,
            isBlurEnabled = barBlur,
            docked = ui.dockedBar,
            effects = ui.glass,
            collapse = collapse,
            onBarExpand = onBarExpand,
            backTitle = if (back != null) backTitle else null,
            onBack = { goBack?.invoke() },
        )
        LocalPanelHost.current?.let { PanelLayer(it, glass) }
    }
}

/** Content under the top edge or the bar, blurred toward the screen edge under a tinted fade. */
@Composable
private fun EdgeBlur(backdrop: Backdrop?, tint: Color, top: Boolean, height: Dp, modifier: Modifier) {
    val colors = listOf(Color.Black, Color.Transparent).let { if (top) it else it.reversed() }
    val overlay = listOf(tint.copy(alpha = 0.65f), Color.Transparent).let { if (top) it else it.reversed() }
    Box(modifier.fillMaxWidth().height(height)) {
        if (backdrop != null) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.verticalGradient(colors), blendMode = BlendMode.DstIn)
                    }
                    .drawBackdrop(backdrop, shape = { RectangleShape }, effects = { blur(14.dp.toPx()) })
            )
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(overlay)))
    }
}
