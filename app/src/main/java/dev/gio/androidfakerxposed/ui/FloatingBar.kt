/*
 * The glass bottom bars from Redmagic Tools 2.0 (glassbar/GlassBottomBar.kt), ported there from
 * Gio470/NPatch (miuix branch): FloatingGlassBottomBar, DampedDragAnimation and InteractiveHighlight.
 * The docked bar is from Gio470/Bus-tracker's AxManager, the back bar after sameerasw/essentials'
 * floating toolbar. Both bars fold down to one bubble as the page scrolls (see BarCollapseState).
 */
package dev.gio.androidfakerxposed.ui

import android.annotation.SuppressLint
import android.graphics.RuntimeShader
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastFirstOrNull
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

internal data class GlassBottomBarTab(val glyph: String, val label: String)

internal data class GlassBottomBarColors(
    val background: Color,
    val container: Color,
    val accent: Color,
    val onSurface: Color,
    /** The unselected tab's colour: dimmer and greyer than [onSurface]. */
    val onSurfaceVariant: Color = onSurface,
    val isLightTheme: Boolean,
    /**
     * The theme's accent as the palette has it, which the glass takes its colour from with Dynamic tint
     * on. Not [accent], which is pushed to be vivid whatever the theme is.
     */
    val tintSource: Color = accent,
)

/** A bar's wash: neutral, or the theme's own colour with Dynamic tint on, as much of it as Tint asks for. */
private fun GlassBottomBarColors.glassWash(effects: GlassEffects): Color =
    Color(
        GlassTint.bar(
            background.toArgb(),
            isLightTheme,
            effects.tintAlpha,
            accent = if (effects.themedTint) tintSource.toArgb() else null,
        )
    )

/** The press highlight is an AGSL RuntimeShader, which needs Android 13. Below it the bars are plain. */
internal fun isGlassBlurSupported(): Boolean =
    android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU

private val LocalFloatingBottomBarTabScale = staticCompositionLocalOf { { 1f } }

// NPatch's tab width. Against the 56dp pill height it gives the capsule NPatch has.
private val FloatingBottomBarItemMaxWidth = 76.dp
private val LocalFloatingBottomBarItemMinWidth = staticCompositionLocalOf { FloatingBottomBarItemMaxWidth }
private val FloatingBottomBarHorizontalPadding = 4.dp
private val FloatingBottomBarVerticalPadding = 4.dp

/** A tab's icon: the glyph, and the taller box it is given, which holds it at the top. */
private val TabIconSize = 19.sp
private val TabIconBox = 24.dp

/** The gap between a tab's icon and its label, and the line the label sits on. */
private val TabLabelGap = 2.dp
private val TabLabelLineHeight = 14.sp

// The fold runs in two halves. Over the first the bar becomes a row of icons: labels and pill fade,
// the icons settle into the middle of a bar that has come down to their height, and the row closes
// up as the bar shortens. Over the second the row becomes one icon: the others fade, farthest from
// the anchor first, and the anchor moves to the middle. Each number is where in the fold a part ends.

private const val LabelFadeEnd = 0.3f
private const val PillFadeEnd = 0.25f
private const val AnchorAccentEnd = 0.2f
private const val IconSettleEnd = 0.35f
private const val HeightSettleEnd = 0.5f
private const val RegroupStart = 0.5f
private const val FadingTabScale = 0.8f

/** From here on the bar is one button, the bubble, and its tabs are no longer pressed. */
private const val BubbleStart = 0.5f

private fun smoothstep(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * A bar's fold as the things on it see it. The surface shrinks to the bubble by being measured
 * smaller ([foldedSurface], [dockedFoldedSurface]); what is on it is moved here. Everything is read
 * in layout, graphics layers and draw blocks, so the fold redraws the tabs without recomposing them.
 */
@Stable
private class BarFold(
    val count: Int,
    val isLtr: Boolean,
    val accent: Color,
    /** 0 out, 1 folded, and a little under 0 on the bounce that ends an unfold. */
    val progress: () -> Float,
    /** The tab the bar folds down to; between two while the selection moves. */
    val anchor: () -> Float,
    /** How strongly the anchor is marked as the screen showing: 0 while that is Settings. */
    val marked: () -> Float,
    /** The docked bar's fold: edge to edge, its bubble standing in from the screen's end edge, bouncing by rising. */
    val docked: Boolean = false,
    /** Not the bar in use (tabs under an open page, or a back bar whose page has gone): seen, never pressed. */
    val away: Boolean = false,
) {
    val fraction: Float get() = progress().coerceIn(0f, 1f)

    /** Whether the bar is now the bubble. Its own state, so readers hear when it flips and not every frame. */
    val folded: Boolean by derivedStateOf { progress() > BubbleStart }

    val lowered: Float get() = smoothstep(0f, HeightSettleEnd, fraction)

    val settled: Float get() = smoothstep(0f, IconSettleEnd, fraction)

    fun anchorness(index: Int): Float = (1f - abs(index - anchor())).coerceIn(0f, 1f)

    /** How much of a tab that is not the anchor has gone: the farther from the anchor, the sooner. */
    fun gone(index: Int, fraction: Float): Float {
        val distance = abs(index - anchor()).coerceAtMost(4f)
        val away = (1f - anchorness(index))
        return smoothstep(0.4f - 0.05f * distance, 0.78f - 0.08f * distance, fraction) * away
    }

    private fun Density.rowPadding(): Float = if (docked) 0f else FloatingBottomBarHorizontalPadding.toPx()

    /** The surface's start edge now, in px from the bar's own start edge. */
    fun Density.glassStart(barWidth: Float): Float {
        val bubble = FabDiameter.toPx()
        return if (docked) {
            lerp(0f, barWidth - BarHorizontalPadding.toPx() - bubble, fraction)
        } else {
            lerp(0f, barWidth - bubble, progress().coerceAtMost(1f))
        }
    }

    /** Its end edge. The floating bar's never moves; the docked bar's steps in as it comes away from the bottom. */
    fun Density.glassEnd(barWidth: Float): Float =
        if (docked) barWidth - BarHorizontalPadding.toPx() * lowered else barWidth

    /** How far the docked bar is above where it rests: the bounce that ends its unfold. */
    fun Density.rise(): Float = if (docked) (-progress()).coerceAtLeast(0f) * DockedBounce.toPx() else 0f

    /** How much of its room each tab still has as the surface shortens. Never over 1. */
    fun Density.squeeze(tabWidth: Float): Float {
        if (tabWidth <= 0f) return 1f
        val padding = rowPadding()
        val barWidth = padding * 2f + tabWidth * count
        val room = glassEnd(barWidth) - glassStart(barWidth) - padding * 2f
        return (room / (tabWidth * count)).coerceIn(0f, 1f)
    }

    /** How far along the bar, in px, something on tab position [slot] has been moved by the fold. */
    fun Density.shift(slot: Float, tabWidth: Float): Float {
        if (progress() == 0f || tabWidth <= 0f) return 0f
        val padding = rowPadding()
        val barWidth = padding * 2f + tabWidth * count
        val glassCentre = (glassStart(barWidth) + glassEnd(barWidth)) / 2f
        val spacing = tabWidth * squeeze(tabWidth)
        // The row's own middle sits on the surface's middle to begin with, the anchor by the end.
        val centred = lerp((count - 1) / 2f, anchor(), smoothstep(RegroupStart, 1f, fraction))
        val folded = glassCentre + (slot - centred) * spacing
        val rest = padding + tabWidth * (slot + 0.5f)
        return if (isLtr) folded - rest else rest - folded
    }
}

private val LocalBarFold = staticCompositionLocalOf<BarFold?> { null }

/**
 * Sizes the bar's surface for the fold: from its whole slot down to a circle the size of the Settings
 * button, held against the slot's end edge. Measured smaller rather than scaled, so a capsule's ends do
 * not squash and the glass samples the right part of what is behind it.
 */
private fun Modifier.foldedSurface(progress: () -> Float): Modifier = layout { measurable, constraints ->
    if (!constraints.hasBoundedWidth || !constraints.hasBoundedHeight) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
    val slotWidth = constraints.maxWidth
    val slotHeight = constraints.maxHeight
    val bubble = FabDiameter.roundToPx().coerceAtMost(minOf(slotWidth, slotHeight))
    val at = progress()
    // Under 0 the width runs past the slot, which is the bounce. The height is done by half way.
    val width = lerp(slotWidth.toFloat(), bubble.toFloat(), at.coerceAtMost(1f)).fastRoundToInt()
    val lowered = smoothstep(0f, HeightSettleEnd, at.coerceIn(0f, 1f))
    val height = lerp(slotHeight.toFloat(), bubble.toFloat(), lowered).fastRoundToInt()
    val placeable = measurable.measure(Constraints.fixed(width, height))
    layout(slotWidth, slotHeight) {
        placeable.placeRelative(slotWidth - width, (slotHeight - height) / 2)
    }
}

/** The space above and below the docked bar's row of tabs. */
private val DockedRowPadding = 10.dp

/** The space above and below what is in a docked tab, and the height of its icon's box. */
private val DockedItemPadding = 4.dp
private val DockedIconBoxHeight = 32.dp

/** How far above the navigation inset the docked bar's bubble stands: where the floating Settings button stands. */
private val DockedBubbleLift = 16.dp

/** How high the docked bar's top would go at a fold of -1; the unfold's few hundredths under 0 come to a few dp. */
private val DockedBounce = 140.dp

/**
 * Sizes the docked bar's surface for the fold: from the whole slot, edge to edge and down past the
 * bottom of the screen, to a circle the size of the Settings button clear of the end and bottom edges.
 * [sunk] is how much of the slot is under the row of tabs: the hidden rounding and the navigation inset.
 */
private fun Modifier.dockedFoldedSurface(
    fold: BarFold,
    sunk: Dp,
    /** How far the bar is a page's back row, which is lower than the row of tabs. */
    backness: () -> Float = { 0f },
): Modifier = layout { measurable, constraints ->
    if (!constraints.hasBoundedWidth || !constraints.hasBoundedHeight) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
    val slotWidth = constraints.maxWidth
    val slotHeight = constraints.maxHeight
    val lowered = fold.lowered
    val bubbleBottom = slotHeight - sunk.toPx() - DockedBubbleLift.toPx()
    val start = with(fold) { glassStart(slotWidth.toFloat()) }
    val end = with(fold) { glassEnd(slotWidth.toFloat()) }
    val backRowHeight = (DockedRowPadding * 2 + BackButtonSize + sunk).toPx()
    val restTop = (slotHeight - backRowHeight).coerceAtLeast(0f) * backness().coerceIn(0f, 1f)
    val top = lerp(restTop, bubbleBottom - FabDiameter.toPx(), lowered) - with(fold) { rise() }
    val bottom = lerp(slotHeight.toFloat(), bubbleBottom, lowered)
    val width = (end - start).fastRoundToInt().coerceAtLeast(0)
    val height = (bottom - top).fastRoundToInt().coerceAtLeast(0)
    val placeable = measurable.measure(Constraints.fixed(width, height))
    layout(slotWidth, slotHeight) {
        placeable.placeRelative(end.fastRoundToInt() - width, bottom.fastRoundToInt() - height)
    }
}

/**
 * The bottom bars over the page: the floating capsule with a Settings button beside it, or the docked
 * full-width bar with Settings as a tab. While a page is open the bar becomes the way back out of it,
 * changing face on a spring rather than being swapped between frames.
 */
@Composable
internal fun GlassBars(
    tabs: List<GlassBottomBarTab>,
    selectedIndex: () -> Int,
    onSelected: (Int) -> Unit,
    onSettings: () -> Unit,
    isOnSettings: () -> Boolean,
    colors: GlassBottomBarColors,
    backdrop: Backdrop?,
    isBlurEnabled: Boolean,
    docked: Boolean,
    effects: GlassEffects,
    collapse: BarCollapseState,
    /** The folded bar was tapped. It unfolds by itself; this is for the tap's sound and feel. */
    onBarExpand: () -> Unit,
    /** The page open over the tabs, or null when none is: non-null puts the bar in back mode. */
    backTitle: String?,
    onBack: () -> Unit,
) {
    // The fold's spring runs on this composition's frame clock.
    val collapseScope = rememberCoroutineScope()
    SideEffect { collapse.scope = collapseScope }
    val still = LocalUi.current.effectiveMotion == Motion.OFF

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val available = maxWidth - BarHorizontalPadding * 2 - FloatingBottomBarHorizontalPadding * 2 -
            BarToFabGap - FabDiameter
        val itemMinWidth = minOf(FloatingBottomBarItemMaxWidth, available / tabs.size)

        // 0 is the row of tabs, 1 the back bar.
        val pageOpen = backTitle != null
        val swap = remember { Animatable(if (pageOpen) 1f else 0f) }
        LaunchedEffect(pageOpen) {
            val to = if (pageOpen) 1f else 0f
            if (still) swap.snapTo(to) else swap.animateTo(to, SwapSpring)
        }
        // The name the back bar goes out under, once there is no page to ask.
        val titleKept = remember { arrayOf("") }
        if (backTitle != null) titleKept[0] = backTitle
        val shownTitle = backTitle ?: titleKept[0]
        val pageOpenNow by rememberUpdatedState(pageOpen)
        val backShowing by remember { derivedStateOf { pageOpenNow || swap.value > 0f } }
        val fullyBack by remember { derivedStateOf { pageOpenNow && swap.value >= 1f } }

        if (docked) {
            // One surface for both faces, the row of tabs' own; a page's back row is laid over it.
            Box(Modifier.align(Alignment.BottomCenter), contentAlignment = Alignment.BottomCenter) {
                DockedGlassBottomBar(
                    tabs = tabs,
                    selectedIndex = selectedIndex,
                    onSelected = onSelected,
                    onSettings = onSettings,
                    isOnSettings = isOnSettings,
                    collapse = collapse,
                    onExpand = onBarExpand,
                    colors = colors,
                    backdrop = backdrop,
                    isBlurEnabled = isBlurEnabled,
                    effects = effects,
                    away = pageOpen,
                    swap = { swap.value },
                )
                if (backShowing) {
                    DockedBackGlassBar(
                        title = shownTitle,
                        onBack = onBack,
                        colors = colors,
                        effects = effects,
                        collapse = collapse,
                        live = pageOpen,
                        swap = { swap.value },
                    )
                }
            }
        } else {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 12.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
                contentAlignment = Alignment.CenterEnd,
            ) {
                val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
                var tabRowWidth by remember { mutableIntStateOf(0) }

                if (backShowing) {
                    // Under the row of tabs: its surface is solid and would hide the tabs before they faded.
                    BackGlassBar(
                        title = shownTitle,
                        onBack = onBack,
                        colors = colors,
                        backdrop = backdrop,
                        isBlurEnabled = isBlurEnabled,
                        effects = effects,
                        collapse = collapse,
                        live = pageOpen,
                        swap = { swap.value },
                        tabRowWidth = { tabRowWidth },
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                Box(
                    Modifier
                        .padding(end = BarHorizontalPadding + BarToFabGap + FabDiameter)
                        .onSizeChanged { tabRowWidth = it.width }
                        .graphicsLayer {
                            val gone = smoothstep(0f, SwapTabsGone, swap.value)
                            alpha = 1f - gone
                            translationX = -SwapSlide.toPx() * gone * if (isLtr) 1f else -1f
                        }
                ) {
                    CompositionLocalProvider(LocalFloatingBottomBarItemMinWidth provides itemMinWidth) {
                        GlassBottomBar(
                            tabs = tabs,
                            selectedIndex = selectedIndex,
                            onSelected = onSelected,
                            isOnSettings = isOnSettings,
                            collapse = collapse,
                            onExpand = onBarExpand,
                            colors = colors,
                            backdrop = backdrop,
                            isBlurEnabled = isBlurEnabled,
                            effects = effects,
                            away = pageOpen,
                            handedOff = { backShowing },
                        )
                    }
                }
                // Gone once a page's bar has taken over: its bubble goes in this corner.
                if (!fullyBack) {
                    SettingsFab(
                        onClick = { if (!pageOpen) onSettings() },
                        selected = isOnSettings(),
                        colors = colors,
                        backdrop = backdrop,
                        isBlurEnabled = isBlurEnabled,
                        effects = effects,
                        // A quarter turn with the fold, which lands the gear's teeth where they started.
                        spin = { collapse.progress * 90f },
                        modifier = Modifier
                            .padding(end = BarHorizontalPadding)
                            .graphicsLayer { alpha = 1f - smoothstep(0f, SwapTabsGone, swap.value) },
                    )
                }
            }
        }
    }
}

/** NPatch's padding around the bar. */
private val BarHorizontalPadding = 12.dp

/** Gap between the tab pill's end edge and the Settings button. */
private val BarToFabGap = 12.dp

/** The Settings button's size, and the size the tab row folds down to beside it. */
private val FabDiameter = 56.dp

/** The space between the floating back bar's ends and what is on it. */
private val BackBarPadding = 8.dp

/** The back button: the disc the arrow is on. */
private val BackButtonSize = 48.dp

/** How far in from the screen's edges the docked back bar's button and title stand. */
private val DockedBackInset = 12.dp

private const val BackDiscFadeEnd = 0.5f

/** Sooner than a tab's label: the name rides the start edge toward the far corner. */
private const val BackTitleFadeEnd = 0.2f

/** Between the row of tabs and a back bar. No bounce: one surface is handed over for another at each end. */
private val SwapSpring = spring<Float>(dampingRatio = 1f, stiffness = 380f, visibilityThreshold = 0.001f)

private const val SwapTabsGone = 0.4f
private const val SwapBackStart = 0.35f
private const val SwapBackShown = 0.85f

/** How far what is on the bar slides as it changes face, the way the page itself moves. */
private val SwapSlide = 14.dp

/** How much wider, each side, the floating back bar would be at a fold of -1. */
private val BackBarBounce = 90.dp

/**
 * The floating bar in back mode: a way out of a page, and its name. It folds as the tab bar does, to a
 * bubble in the Settings button's corner that is still the back button. Its surface starts as the row
 * of tabs' own, in the same place at the same size, so the bar is seen to change and not be replaced.
 */
@Composable
private fun BackGlassBar(
    title: String,
    onBack: () -> Unit,
    colors: GlassBottomBarColors,
    backdrop: Backdrop?,
    isBlurEnabled: Boolean,
    effects: GlassEffects,
    modifier: Modifier = Modifier,
    collapse: BarCollapseState? = null,
    live: Boolean = true,
    swap: () -> Float = { 1f },
    /** How wide the row of tabs is with the space before it, in px; 0 for no row to come out of. */
    tabRowWidth: () -> Int = { 0 },
) {
    val frosted = backdrop != null && isBlurEnabled
    val containerColor = colors.glassWash(effects)
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val accent = colors.accent
    val fold = remember(collapse, isLtr, accent, live) {
        BarFold(
            count = 1,
            isLtr = isLtr,
            accent = accent,
            progress = { collapse?.progress ?: 0f },
            anchor = { 0f },
            marked = { 0f },
            away = !live,
        )
    }
    val across = { if (tabRowWidth() > 0) swap().coerceIn(0f, 1f) else 1f }

    Layout(
        modifier = modifier.fillMaxWidth().height(64.dp),
        content = {
            Box(
                if (frosted) {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { CircleShape },
                        effects = {
                            vibrancy()
                            blur(effects.blurRadiusDp.dp.toPx())
                            // Capped at the capsule's radius, past which the shader's seam shows.
                            lens(
                                refractionHeight = lerp(
                                    effects.refractionHeightDp,
                                    minOf(effects.refractionHeightDp, 32f),
                                    across(),
                                ).dp.toPx(),
                                refractionAmount = effects.refractionAmountDp.dp.toPx(),
                                depthEffect = effects.depthEffect,
                                chromaticAberration = effects.dispersion,
                            )
                        },
                        highlight = { Highlight.Default },
                        shadow = {
                            Shadow.Default.copy(color = Color.Black.copy(if (colors.isLightTheme) 0.06f else 0.12f))
                        },
                        onDrawSurface = { drawRect(containerColor) },
                    )
                } else {
                    Modifier.background(containerColor.copy(alpha = 0.94f), CircleShape)
                }
            )
            Row(Modifier.padding(horizontal = BackBarPadding), verticalAlignment = Alignment.CenterVertically) {
                BackBarButton(onBack, colors, fold)
                Text(
                    text = title,
                    color = colors.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .graphicsLayer {
                            alpha = 1f - smoothstep(0f, BackTitleFadeEnd, fold.fraction)
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        }
                        .padding(horizontal = 12.dp)
                        .widthIn(min = 100.dp, max = 250.dp),
                )
                // Balances the back button so the title is centred across the capsule.
                Spacer(Modifier.size(BackButtonSize))
            }
            FoldedBarButton(fold, "Back", "Go back", onClick = onBack)
        },
    ) { measurables, constraints ->
        val slotWidth = constraints.maxWidth
        val slotHeight = constraints.maxHeight
        val margin = BarHorizontalPadding.roundToPx()
        val row = measurables[1].measure(
            Constraints(maxWidth = (slotWidth - margin * 2).coerceAtLeast(0), minHeight = slotHeight, maxHeight = slotHeight)
        )
        val lowered = fold.lowered
        val bubble = FabDiameter.roundToPx().toFloat()
        // Its own place: as wide as what is on it and centred; folded, the bubble in from the end edge.
        val restStart = (slotWidth - row.width) / 2f
        val ownStart = lerp(restStart, slotWidth - margin - bubble, fold.fraction)
        val ownEnd = lerp(restStart + row.width, (slotWidth - margin).toFloat(), lowered)
        // The row of tabs' place, the way foldedSurface works it out.
        val tabsWidth = (tabRowWidth() - margin).coerceAtLeast(0).toFloat()
        val tabsEnd = (slotWidth - (BarHorizontalPadding + BarToFabGap + FabDiameter).roundToPx()).toFloat()
        val tabsStart = tabsEnd - lerp(tabsWidth, bubble, fold.progress().coerceAtMost(1f))
        val into = across()
        val start = lerp(tabsStart, ownStart, into)
        val end = lerp(tabsEnd, ownEnd, into)
        // The bounce that ends an unfold: a little wider on both sides, and back.
        val stretch = (-fold.progress()).coerceAtLeast(0f) * BackBarBounce.toPx() * into
        val width = (end - start + stretch * 2f).fastRoundToInt().coerceAtLeast(0)
        val height = lerp(slotHeight.toFloat(), bubble, lowered).fastRoundToInt()
        val surface = measurables[0].measure(Constraints.fixed(width, height))
        val button = measurables.getOrNull(2)?.measure(Constraints())
        val closeUp = (BackBarPadding.toPx() - (bubble - BackButtonSize.toPx()) / 2f) * lowered
        val centring = ((end - start) - (ownEnd - ownStart)) / 2f
        layout(slotWidth, slotHeight) {
            surface.placeRelative((end + stretch).fastRoundToInt() - width, (slotHeight - height) / 2)
            row.placeRelativeWithLayer((start - closeUp + centring).fastRoundToInt(), 0) {
                val shown = smoothstep(SwapBackStart, SwapBackShown, swap())
                alpha = shown
                translationX = SwapSlide.toPx() * (1f - shown) * if (isLtr) 1f else -1f
            }
            button?.placeRelative(slotWidth - margin - button.width, (slotHeight - button.height) / 2)
        }
    }
}

/** The back arrow on a disc that sets it apart from the bar; the disc goes as the bar folds. */
@Composable
private fun BackBarButton(onBack: () -> Unit, colors: GlassBottomBarColors, fold: BarFold) {
    Box(
        modifier = Modifier
            .size(BackButtonSize)
            .clip(CircleShape)
            .drawBehind {
                drawRect(colors.background, alpha = 1f - smoothstep(0f, BackDiscFadeEnd, fold.fraction))
            }
            .semantics {
                contentDescription = "Back"
                // Folded, the bubble over this is the one way back a screen reader is told about.
                if (fold.folded || fold.away) hideFromAccessibility()
            }
            .then(if (fold.away) Modifier else Modifier.clickable(onClick = onBack)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = Glyphs.BACK,
            color = colors.accent,
            fontSize = 17.sp,
            fontFamily = FaSolid,
            lineHeight = 17.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Back mode for the docked bar: the back button at the start and the page's name centred, on the
 * docked bar's own surface, so the bar stays where it is while what is on it changes.
 */
@Composable
private fun DockedBackGlassBar(
    title: String,
    onBack: () -> Unit,
    colors: GlassBottomBarColors,
    effects: GlassEffects,
    collapse: BarCollapseState? = null,
    live: Boolean = true,
    swap: () -> Float = { 1f },
) {
    val corner = effects.dockedCornerDp.dp
    val sunk = corner + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val accent = colors.accent
    val fold = remember(collapse, isLtr, accent, live) {
        BarFold(
            count = 1,
            isLtr = isLtr,
            accent = accent,
            progress = { collapse?.progress ?: 0f },
            anchor = { 0f },
            marked = { 0f },
            docked = true,
            away = !live,
        )
    }
    Box(Modifier.fillMaxWidth().graphicsLayer { translationY = corner.toPx() }) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    // What is on the bar rides its start edge as it folds, the button closing up to the bubble's middle.
                    val bubble = FabDiameter.toPx()
                    val closeUp = DockedBackInset.toPx() - (bubble - BackButtonSize.toPx()) / 2f
                    val along = with(fold) { glassStart(size.width) } - closeUp * fold.lowered
                    val shown = smoothstep(SwapBackStart, SwapBackShown, swap())
                    alpha = shown
                    val across = along + SwapSlide.toPx() * (1f - shown)
                    translationX = if (isLtr) across else -across
                    val buttonMiddle = DockedRowPadding.toPx() + BackButtonSize.toPx() / 2f
                    val bubbleMiddle = size.height - sunk.toPx() - DockedBubbleLift.toPx() - bubble / 2f
                    translationY = (bubbleMiddle - buttonMiddle) * fold.lowered - with(fold) { rise() } / 2f
                }
                .padding(start = DockedBackInset, end = DockedBackInset, top = DockedRowPadding, bottom = DockedRowPadding + sunk),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackBarButton(onBack, colors, fold)
            Text(
                text = title,
                color = colors.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .graphicsLayer {
                        alpha = 1f - smoothstep(0f, BackTitleFadeEnd, fold.fraction)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                    .padding(horizontal = 12.dp),
            )
            Spacer(Modifier.size(BackButtonSize))
        }
        FoldedBarButton(
            fold = fold,
            description = "Back",
            actionLabel = "Go back",
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = BarHorizontalPadding)
                .offset(y = -(sunk + DockedBubbleLift)),
            onClick = onBack,
        )
    }
}

/** The docked bar's surface: glass or a plain fill, with corners that round up to the bubble's as it folds. */
private fun Modifier.dockedBarSurface(
    fold: BarFold,
    corner: Dp,
    colors: GlassBottomBarColors,
    backdrop: Backdrop?,
    frosted: Boolean,
    effects: GlassEffects,
): Modifier {
    // Uniform corners: the bar is pushed down by this radius so the bottom rounding is off the screen.
    val shape = RoundedCornerShape(corner)
    return if (frosted && backdrop != null) {
        drawBackdrop(
            backdrop = backdrop,
            shape = {
                val lowered = fold.lowered
                if (lowered == 0f) shape else RoundedCornerShape(corner + (FabDiameter / 2 - corner) * lowered)
            },
            effects = {
                vibrancy()
                blur(effects.blurRadiusDp.dp.toPx())
                // Capped at the corner radius to keep the lens shader's seam out of the rim.
                lens(
                    refractionHeight = minOf(effects.refractionHeightDp, effects.dockedCornerDp).dp.toPx(),
                    refractionAmount = effects.refractionAmountDp.dp.toPx(),
                    depthEffect = effects.depthEffect,
                    chromaticAberration = effects.dispersion,
                )
            },
            highlight = { Highlight.Default },
            shadow = { Shadow.Default.copy(color = Color.Black.copy(if (colors.isLightTheme) 0.06f else 0.12f)) },
            onDrawSurface = { drawRect(colors.glassWash(effects)) },
        )
    } else {
        drawBehind {
            val radius = (corner + (FabDiameter / 2 - corner) * fold.lowered).toPx()
            drawRoundRect(colors.container, cornerRadius = CornerRadius(radius))
        }
    }
}

/** The Settings button, pinned near the screen's end edge; the tab bar grows and shrinks to its left. */
@Composable
private fun SettingsFab(
    onClick: () -> Unit,
    colors: GlassBottomBarColors,
    backdrop: Backdrop?,
    isBlurEnabled: Boolean,
    effects: GlassEffects,
    /** Settings is the screen showing: tinted with the accent like a selected tab. */
    selected: Boolean = false,
    /** Degrees to turn the gear, read in its graphics layer. */
    spin: () -> Float = { 0f },
    modifier: Modifier = Modifier,
) {
    val frosted = backdrop != null && isBlurEnabled
    val selection by animateFloatAsState(if (selected) 1f else 0f, tween(220), label = "settingsFabSelection")
    val selectionTint = colors.accent.copy(alpha = if (colors.isLightTheme) 0.20f else 0.26f)
    val iconColor by animateColorAsState(
        if (selected) colors.accent else colors.onSurface,
        tween(220),
        label = "settingsFabIcon",
    )

    FloatingActionButton(
        onClick = onClick,
        modifier = modifier.then(
            if (frosted) {
                Modifier.drawBackdrop(
                    backdrop = backdrop,
                    shape = { CircleShape },
                    effects = {
                        vibrancy()
                        blur(effects.blurRadiusDp.dp.toPx())
                        lens(
                            refractionHeight = effects.refractionHeightDp.dp.toPx(),
                            refractionAmount = effects.refractionAmountDp.dp.toPx(),
                            depthEffect = effects.depthEffect,
                            chromaticAberration = effects.dispersion,
                        )
                    },
                    highlight = { Highlight.Default },
                    shadow = { Shadow.Default.copy(color = Color.Black.copy(if (colors.isLightTheme) 0.06f else 0.12f)) },
                    onDrawSurface = {
                        drawRect(colors.glassWash(effects))
                        drawRect(selectionTint, alpha = selection)
                    },
                )
            } else {
                Modifier
            }
        ),
        containerColor = if (frosted) {
            Color.Transparent
        } else {
            lerp(colors.container, selectionTint.compositeOver(colors.container), selection)
        },
        contentColor = iconColor,
        shape = CircleShape,
        elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
    ) {
        Text(
            text = Glyphs.SETTINGS,
            modifier = Modifier.graphicsLayer { rotationZ = spin() },
            fontSize = 19.sp,
            fontFamily = FaSolid,
            lineHeight = 19.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** Sized to its own content, so it grows and shrinks by its start edge while its end edge stays by the Settings button. */
@Composable
private fun GlassBottomBar(
    tabs: List<GlassBottomBarTab>,
    selectedIndex: () -> Int,
    onSelected: (Int) -> Unit,
    colors: GlassBottomBarColors,
    backdrop: Backdrop?,
    isBlurEnabled: Boolean,
    effects: GlassEffects,
    collapse: BarCollapseState,
    modifier: Modifier = Modifier,
    onExpand: () -> Unit = {},
    isOnSettings: () -> Boolean = { false },
    away: Boolean = false,
    /** A page's back bar is drawing the surface in this one's place, so this row draws none under it. */
    handedOff: () -> Boolean = { false },
) {
    val hasGlassPill = isBlurEnabled && backdrop != null
    FloatingGlassBottomBar(
        modifier = modifier.padding(start = BarHorizontalPadding),
        selectedIndex = selectedIndex,
        onSelected = onSelected,
        showIndicator = { !isOnSettings() },
        away = away,
        handedOff = handedOff,
        collapse = collapse,
        onExpand = onExpand,
        tabsCount = tabs.size,
        backdrop = backdrop,
        isBlurEnabled = isBlurEnabled,
        colors = colors,
        effects = effects,
    ) {
        tabs.forEachIndexed { index, tab ->
            val isSelected = !isOnSettings() && selectedIndex() == index
            val itemColor by animateColorAsState(
                if (isSelected && !hasGlassPill) colors.accent else colors.onSurfaceVariant.copy(alpha = 0.75f),
                tween(220),
                label = "barItemColor",
            )
            FloatingGlassBottomBarItem(
                onClick = { onSelected(index) },
                selected = isSelected,
                label = tab.label,
                index = index,
                // Without the glass pill (blur off, or below Android 13) each tab draws its own.
                pill = if (!hasGlassPill && isSelected) colors.accent.copy(alpha = 0.22f) else null,
            ) {
                FloatingGlassBottomBarIcon(glyph = tab.glyph, color = itemColor, index = index)
                FloatingGlassBottomBarLabel(tab.label, itemColor, index = index)
            }
        }
    }
}

@Composable
private fun RowScope.FloatingGlassBottomBarItem(
    onClick: () -> Unit,
    selected: Boolean = false,
    label: String,
    modifier: Modifier = Modifier,
    index: Int = 0,
    pill: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scale = LocalFloatingBottomBarTabScale.current
    val fold = LocalBarFold.current
    // Folded, a tab is not a button: it would take presses meant for the bubble and the page beside it.
    val pressable = fold == null || !(fold.folded || fold.away)
    Column(
        modifier
            .defaultMinSize(minWidth = LocalFloatingBottomBarItemMinWidth.current)
            .then(
                if (fold != null) {
                    // Moving and fading are two layers: a layer both moved and faded can be cut to where it stood.
                    Modifier
                        .graphicsLayer { translationX = with(fold) { shift(index.toFloat(), size.width) } }
                        .graphicsLayer {
                            val gone = fold.gone(index, fold.fraction)
                            if (gone > 0f) {
                                alpha = 1f - gone
                                val shrunk = lerp(1f, FadingTabScale, gone)
                                scaleX = shrunk
                                scaleY = shrunk
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            }
                        }
                } else {
                    Modifier
                }
            )
            .then(
                if (pill != null) {
                    Modifier.drawBehind {
                        val shown = if (fold == null) 1f else 1f - smoothstep(0f, PillFadeEnd, fold.fraction)
                        if (shown > 0f) {
                            val width = if (fold == null) size.width else size.width * with(fold) { squeeze(size.width) }
                            drawRoundRect(
                                color = pill,
                                topLeft = Offset((size.width - width) / 2f, 0f),
                                size = Size(width, size.height),
                                cornerRadius = CornerRadius(size.minDimension / 2f),
                                alpha = shown,
                            )
                        }
                    }
                } else {
                    Modifier
                }
            )
            .clearAndSetSemantics {
                if (pressable) {
                    this.selected = selected
                    contentDescription = label
                }
            }
            .then(
                if (pressable) {
                    Modifier.clickable(interactionSource = null, indication = null, role = Role.Tab, onClick = onClick)
                } else {
                    Modifier
                }
            )
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                val s = scale()
                scaleX = s
                scaleY = s
            },
        verticalArrangement = Arrangement.spacedBy(TabLabelGap, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/**
 * The floating bar in glass: the surface, the tabs on it and the pill marking the selected one,
 * stacked as siblings because the surface is the only one the fold re-measures.
 */
@Composable
private fun FloatingGlassBottomBar(
    modifier: Modifier = Modifier,
    selectedIndex: () -> Int,
    onSelected: (index: Int) -> Unit,
    backdrop: Backdrop?,
    tabsCount: Int,
    colors: GlassBottomBarColors,
    effects: GlassEffects,
    collapse: BarCollapseState,
    onExpand: () -> Unit = {},
    isBlurEnabled: Boolean = true,
    /** False while no tab is the screen showing (Settings): the pill fades out. */
    showIndicator: () -> Boolean = { true },
    away: Boolean = false,
    handedOff: () -> Boolean = { false },
    content: @Composable RowScope.() -> Unit,
) {
    if (!isBlurEnabled || backdrop == null) {
        FloatingGlassBottomBarFallback(
            modifier = modifier,
            containerColor = colors.container,
            accentColor = colors.accent,
            selectedIndex = selectedIndex,
            tabsCount = tabsCount,
            collapse = collapse,
            onExpand = onExpand,
            away = away,
            handedOff = handedOff,
            content = content,
        )
        return
    }

    val isInLightTheme = colors.isLightTheme
    val accentColor = colors.accent
    val containerColor = colors.glassWash(effects)

    val tabsBackdrop = rememberLayerBackdrop()
    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val animationScope = rememberCoroutineScope()

    var tabWidthPx by remember { mutableFloatStateOf(0f) }
    var totalWidthPx by remember { mutableFloatStateOf(0f) }

    val offsetAnimation = remember { Animatable(0f) }
    val panelOffset by remember(density) {
        derivedStateOf {
            if (totalWidthPx == 0f) {
                0f
            } else {
                val fraction = (offsetAnimation.value / totalWidthPx).fastCoerceIn(-1f, 1f)
                with(density) {
                    FloatingBottomBarHorizontalPadding.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }
    }

    var currentIndex by remember(selectedIndex) { mutableIntStateOf(selectedIndex()) }
    val indicatorAlpha by animateFloatAsState(if (showIndicator()) 1f else 0f, tween(220), label = "barIndicatorAlpha")

    class DampedDragAnimationHolder {
        var instance: DampedDragAnimation? = null
    }

    val holder = remember { DampedDragAnimationHolder() }
    val dampedDragAnimation = remember(animationScope, tabsCount, density, isLtr) {
        DampedDragAnimation(
            animationScope = animationScope,
            initialValue = selectedIndex().toFloat(),
            valueRange = 0f..(tabsCount - 1).toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 78f / 56f,
            canDrag = { offset ->
                val anim = holder.instance ?: return@DampedDragAnimation true
                if (tabWidthPx == 0f) return@DampedDragAnimation false
                val indicatorX = anim.value * tabWidthPx
                val padding = with(density) { FloatingBottomBarHorizontalPadding.toPx() }
                val globalTouchX = if (isLtr) {
                    padding + indicatorX + offset.x
                } else {
                    totalWidthPx - padding - tabWidthPx - indicatorX + offset.x
                }
                globalTouchX in 0f..totalWidthPx
            },
            onDragStarted = {},
            onDragStopped = {
                val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                currentIndex = targetIndex
                animateToValue(targetIndex.toFloat())
                animationScope.launch { offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f)) }
            },
            onDrag = { _, dragAmount ->
                if (tabWidthPx > 0) {
                    updateValue(
                        (targetValue + dragAmount.x / tabWidthPx * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    )
                    animationScope.launch { offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x) }
                }
            },
        ).also { holder.instance = it }
    }

    LaunchedEffect(selectedIndex) {
        snapshotFlow { selectedIndex() }.collectLatest { currentIndex = it }
    }
    LaunchedEffect(dampedDragAnimation) {
        snapshotFlow { currentIndex }.drop(1).collectLatest { index ->
            dampedDragAnimation.animateToValue(index.toFloat())
            onSelected(index)
        }
    }

    val interactiveHighlight = remember(animationScope, tabWidthPx) {
        InteractiveHighlight(
            animationScope = animationScope,
            position = { size, _ ->
                Offset(
                    if (isLtr) {
                        (dampedDragAnimation.value + 0.5f) * tabWidthPx + panelOffset
                    } else {
                        size.width - (dampedDragAnimation.value + 0.5f) * tabWidthPx + panelOffset
                    },
                    size.height / 2f,
                )
            },
        )
    }

    // The pill is the anchor: the bar folds down to whichever tab the pill is on.
    val fold = remember(collapse, tabsCount, isLtr, accentColor, dampedDragAnimation, away) {
        BarFold(
            count = tabsCount,
            isLtr = isLtr,
            accent = accentColor,
            progress = { collapse.progress },
            anchor = { dampedDragAnimation.value },
            marked = { indicatorAlpha },
            away = away,
        )
    }

    Box(modifier = modifier.width(IntrinsicSize.Min), contentAlignment = Alignment.CenterStart) {
        // The glass, with nothing inside it: the one piece the fold re-measures.
        Box(
            Modifier
                .matchParentSize()
                .foldedSurface { collapse.progress }
                .graphicsLayer {
                    translationX = panelOffset
                    // Two panes of glass over one spot would show as one twice as dark.
                    alpha = if (handedOff()) 0f else 1f
                }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { CircleShape },
                    effects = {
                        vibrancy()
                        blur(effects.blurRadiusDp.dp.toPx())
                        lens(
                            refractionHeight = effects.refractionHeightDp.dp.toPx(),
                            refractionAmount = effects.refractionAmountDp.dp.toPx(),
                            depthEffect = effects.depthEffect,
                            chromaticAberration = effects.dispersion,
                        )
                    },
                    highlight = { Highlight.Default },
                    shadow = { Shadow.Default.copy(color = Color.Black.copy(if (isInLightTheme) 0.06f else 0.12f)) },
                    layerBlock = {
                        // Against the bar's full width, so the swell under a press is the same at any size.
                        if (totalWidthPx > 0f) {
                            val s = lerp(1f, 1f + 16.dp.toPx() / totalWidthPx, dampedDragAnimation.pressProgress)
                            scaleX = s
                            scaleY = s
                        }
                    },
                    onDrawSurface = { drawRect(containerColor) },
                )
                .then(interactiveHighlight.modifier)
        )

        CompositionLocalProvider(LocalBarFold provides fold) {
            Row(
                Modifier
                    .clearAndSetSemantics {}
                    .onGloballyPositioned { coords ->
                        totalWidthPx = coords.size.width.toFloat()
                        val contentWidthPx = totalWidthPx - with(density) { FloatingBottomBarHorizontalPadding.toPx() * 2f }
                        tabWidthPx = contentWidthPx / tabsCount
                    }
                    .graphicsLayer {
                        translationX = panelOffset
                        if (totalWidthPx > 0f) {
                            val s = lerp(1f, 1f + 16.dp.toPx() / totalWidthPx, dampedDragAnimation.pressProgress)
                            scaleX = s
                            scaleY = s
                        }
                    }
                    .height(64.dp)
                    .padding(horizontal = FloatingBottomBarHorizontalPadding, vertical = FloatingBottomBarVerticalPadding),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )

            CompositionLocalProvider(
                LocalFloatingBottomBarTabScale provides { lerp(1f, 1.2f, dampedDragAnimation.pressProgress) }
            ) {
                // Every tab in accent, drawn at alpha 0 only to be recorded into tabsBackdrop: what the pill
                // refracts is an accent copy of the tab under it, which is the tab lighting up as it is dragged.
                Row(
                    Modifier
                        .clearAndSetSemantics {}
                        .semantics { hideFromAccessibility() }
                        .alpha(0f)
                        .layerBackdrop(tabsBackdrop)
                        .graphicsLayer { translationX = panelOffset }
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { CircleShape },
                            effects = {
                                val progress = dampedDragAnimation.pressProgress
                                vibrancy()
                                blur(effects.blurRadiusDp.dp.toPx())
                                lens(
                                    refractionHeight = effects.refractionHeightDp.dp.toPx() * progress,
                                    refractionAmount = effects.refractionAmountDp.dp.toPx() * progress,
                                    depthEffect = effects.depthEffect,
                                    chromaticAberration = effects.dispersion,
                                )
                            },
                            highlight = { Highlight.Default.copy(alpha = dampedDragAnimation.pressProgress) },
                            onDrawSurface = { drawRect(containerColor) },
                        )
                        .then(interactiveHighlight.modifier)
                        .height(56.dp)
                        .padding(horizontal = FloatingBottomBarHorizontalPadding)
                        .graphicsLayer(colorFilter = ColorFilter.tint(accentColor)),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        }

        if (tabWidthPx > 0f) {
            Box(
                Modifier
                    .padding(horizontal = FloatingBottomBarHorizontalPadding)
                    .graphicsLayer {
                        val contentWidth = totalWidthPx - with(density) { FloatingBottomBarHorizontalPadding.toPx() * 2f }
                        val singleTabWidth = contentWidth / tabsCount
                        val progressOffset = dampedDragAnimation.value * singleTabWidth
                        // Carried by the fold with the tab it is on, and gone early in it.
                        translationX = (if (isLtr) progressOffset else -progressOffset) + panelOffset +
                            with(fold) { shift(dampedDragAnimation.value, singleTabWidth) }
                        // Back to full while a finger is on it, so a drag out of Settings shows.
                        alpha = maxOf(indicatorAlpha, dampedDragAnimation.pressProgress) *
                            (1f - smoothstep(0f, PillFadeEnd, fold.fraction))
                        // Folded, unseen or away, it waits below the screen where no press can land on it.
                        val unseen = indicatorAlpha == 0f && dampedDragAnimation.pressProgress == 0f
                        if (fold.folded || unseen || fold.away) translationY = totalWidthPx
                    }
                    .then(interactiveHighlight.gestureModifier)
                    .then(dampedDragAnimation.modifier)
                    .drawBackdrop(
                        backdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop),
                        shape = { CircleShape },
                        effects = {
                            val progress = dampedDragAnimation.pressProgress
                            lens(10.dp.toPx() * progress, 14.dp.toPx() * progress, true)
                        },
                        highlight = { Highlight.Default.copy(alpha = dampedDragAnimation.pressProgress) },
                        shadow = { Shadow(alpha = dampedDragAnimation.pressProgress) },
                        innerShadow = {
                            InnerShadow(
                                radius = 8.dp * dampedDragAnimation.pressProgress,
                                alpha = dampedDragAnimation.pressProgress,
                            )
                        },
                        layerBlock = {
                            scaleX = dampedDragAnimation.scaleX
                            scaleY = dampedDragAnimation.scaleY
                            val velocity = dampedDragAnimation.velocity / 10f
                            scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                            scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                            // As wide as the room its tab has left in the fold.
                            scaleX *= with(fold) { squeeze(size.width) }
                        },
                        onDrawSurface = {
                            val progress = dampedDragAnimation.pressProgress
                            // Accent-tinted: this pill is the only thing on the bar marking the selection.
                            drawRect(
                                color = accentColor.copy(alpha = if (isInLightTheme) 0.20f else 0.26f),
                                alpha = 1f - progress,
                            )
                            drawRect(Color.Black.copy(alpha = 0.03f * progress))
                        },
                    )
                    .height(56.dp)
                    .width(with(density) { ((totalWidthPx - FloatingBottomBarHorizontalPadding.toPx() * 2f) / tabsCount).toDp() })
            )
        }

        FoldedBarButton(fold, "Tabs", "Show tabs", Modifier.align(Alignment.CenterEnd)) {
            collapse.settle(collapsed = false)
            onExpand()
        }
    }
}

/** The floating bar without glass: the same pieces and the same fold, each tab drawing its own pill. */
@Composable
private fun FloatingGlassBottomBarFallback(
    modifier: Modifier = Modifier,
    containerColor: Color,
    accentColor: Color,
    selectedIndex: () -> Int,
    tabsCount: Int,
    collapse: BarCollapseState,
    onExpand: () -> Unit,
    away: Boolean = false,
    handedOff: () -> Boolean = { false },
    content: @Composable RowScope.() -> Unit,
) {
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    // Animated, so a change of tab part way through a fold slides the bar over to it.
    val anchor = animateFloatAsState(
        selectedIndex().toFloat(),
        spring(stiffness = Spring.StiffnessMediumLow),
        label = "barFoldAnchor",
    )
    val fold = remember(collapse, tabsCount, isLtr, accentColor, anchor, away) {
        BarFold(
            count = tabsCount,
            isLtr = isLtr,
            accent = accentColor,
            progress = { collapse.progress },
            anchor = { anchor.value },
            marked = { 0f },
            away = away,
        )
    }
    Box(modifier = modifier.width(IntrinsicSize.Min), contentAlignment = Alignment.CenterStart) {
        Box(
            Modifier
                .matchParentSize()
                .foldedSurface { collapse.progress }
                .graphicsLayer { alpha = if (handedOff()) 0f else 1f }
                .background(containerColor.copy(alpha = 0.94f), CircleShape)
        )
        CompositionLocalProvider(LocalBarFold provides fold) {
            Row(
                modifier = Modifier
                    .height(64.dp)
                    .padding(horizontal = FloatingBottomBarHorizontalPadding, vertical = FloatingBottomBarVerticalPadding),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
        FoldedBarButton(fold, "Tabs", "Show tabs", Modifier.align(Alignment.CenterEnd)) {
            collapse.settle(collapsed = false)
            onExpand()
        }
    }
}

/**
 * While a bar is folded, the bubble left of it is one button: on the tab bar it brings the bar back out,
 * on the back bar it is the back button grown to the bubble's size.
 */
@Composable
private fun FoldedBarButton(
    fold: BarFold,
    description: String,
    actionLabel: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    if (!fold.folded || fold.away) return
    Box(
        modifier
            .size(FabDiameter)
            .clip(CircleShape)
            .semantics { contentDescription = description }
            .clickable(
                interactionSource = null,
                indication = null,
                onClickLabel = actionLabel,
                role = Role.Button,
                onClick = onClick,
            )
    )
}

@Composable
private fun FloatingGlassBottomBarIcon(glyph: String, color: Color, index: Int = 0) {
    val fold = LocalBarFold.current
    Text(
        text = glyph,
        color = foldedTabColor(color, index),
        fontSize = TabIconSize,
        fontFamily = FaSolid,
        lineHeight = TabIconSize,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .size(TabIconBox)
            .then(
                if (fold != null) {
                    // Down to the middle of the bar by the time the label has gone, level with the gear beside it.
                    Modifier.graphicsLayer {
                        val drop = (TabLabelGap.toPx() + TabLabelLineHeight.toPx()) / 2f +
                            (TabIconBox.toPx() - TabIconSize.toPx()) / 2f
                        translationY = drop * smoothstep(0f, IconSettleEnd, fold.fraction)
                    }
                } else {
                    Modifier
                }
            ),
    )
}

/** [color] for the tab at [index], taking the accent as the pill fades if it is the tab the bar folds to. */
@Composable
private fun foldedTabColor(color: Color, index: Int): Color {
    val fold = LocalBarFold.current ?: return color
    val accented by remember(fold, index) {
        derivedStateOf { smoothstep(0f, AnchorAccentEnd, fold.fraction) * fold.anchorness(index) * fold.marked() }
    }
    return if (accented == 0f) color else lerp(color, fold.accent, accented)
}

@Composable
private fun FloatingGlassBottomBarLabel(label: String, color: Color, index: Int = 0) {
    val fold = LocalBarFold.current
    BasicText(
        text = label,
        modifier = if (fold != null) {
            Modifier.graphicsLayer {
                alpha = 1f - smoothstep(0f, LabelFadeEnd, fold.fraction)
                // Text drawn past its own bounds must not be faded through an offscreen buffer.
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
        } else {
            Modifier
        },
        style = TextStyle(
            fontWeight = FontWeight.Normal,
            fontSize = 11.sp,
            lineHeight = TabLabelLineHeight,
            color = foldedTabColor(color, index),
        ),
        maxLines = 1,
        softWrap = false,
        // Free to draw past its bounds, or the drag scale-up crops it.
        overflow = TextOverflow.Visible,
    )
}

private class DampedDragAnimation(
    private val animationScope: CoroutineScope,
    val initialValue: Float,
    val valueRange: ClosedRange<Float>,
    val visibilityThreshold: Float,
    val initialScale: Float,
    val pressedScale: Float,
    val canDrag: (Offset) -> Boolean = { true },
    val onDragStarted: DampedDragAnimation.(position: Offset) -> Unit,
    val onDragStopped: DampedDragAnimation.() -> Unit,
    val onDrag: DampedDragAnimation.(size: IntSize, dragAmount: Offset) -> Unit,
) {
    private val valueAnimationSpec = spring(1f, 1000f, visibilityThreshold)
    private val velocityAnimationSpec = spring(0.5f, 300f, visibilityThreshold * 10f)
    private val pressProgressAnimationSpec = spring(1f, 1000f, 0.001f)
    private val scaleXAnimationSpec = spring(0.6f, 250f, 0.001f)
    private val scaleYAnimationSpec = spring(0.7f, 250f, 0.001f)

    private val valueAnimation = Animatable(initialValue, visibilityThreshold)
    private val velocityAnimation = Animatable(0f, 5f)
    private val pressProgressAnimation = Animatable(0f, 0.001f)
    private val scaleXAnimation = Animatable(initialScale, 0.001f)
    private val scaleYAnimation = Animatable(initialScale, 0.001f)
    private val mutatorMutex = MutatorMutex()
    private val velocityTracker = VelocityTracker()

    val value: Float get() = valueAnimation.value
    val targetValue: Float get() = valueAnimation.targetValue
    val pressProgress: Float get() = pressProgressAnimation.value
    val scaleX: Float get() = scaleXAnimation.value
    val scaleY: Float get() = scaleYAnimation.value
    val velocity: Float get() = velocityAnimation.value

    val modifier: Modifier = Modifier.pointerInput(Unit) {
        inspectDragGestures(
            onDragStart = { down ->
                onDragStarted(down.position)
                press()
            },
            onDragEnd = {
                onDragStopped()
                release()
            },
            onDragCancel = {
                onDragStopped()
                release()
            },
        ) { change, dragAmount ->
            if (canDrag(change.position) && canDrag(change.previousPosition)) onDrag(size, dragAmount)
        }
    }

    fun press() {
        velocityTracker.resetTracking()
        animationScope.launch {
            launch { pressProgressAnimation.animateTo(1f, pressProgressAnimationSpec) }
            launch { scaleXAnimation.animateTo(pressedScale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(pressedScale, scaleYAnimationSpec) }
        }
    }

    fun release() {
        animationScope.launch {
            awaitFrame()
            if (value != targetValue) {
                val threshold = (valueRange.endInclusive - valueRange.start) * 0.025f
                snapshotFlow { valueAnimation.value }
                    .filter { abs(it - valueAnimation.targetValue) < threshold }
                    .first()
            }
            launch { pressProgressAnimation.animateTo(0f, pressProgressAnimationSpec) }
            launch { scaleXAnimation.animateTo(initialScale, scaleXAnimationSpec) }
            launch { scaleYAnimation.animateTo(initialScale, scaleYAnimationSpec) }
        }
    }

    fun updateValue(value: Float) {
        val targetValue = value.coerceIn(valueRange)
        animationScope.launch {
            launch { valueAnimation.animateTo(targetValue, valueAnimationSpec) { updateVelocity() } }
        }
    }

    fun animateToValue(value: Float) {
        animationScope.launch {
            mutatorMutex.mutate {
                press()
                val targetValue = value.coerceIn(valueRange)
                launch { valueAnimation.animateTo(targetValue, valueAnimationSpec) }
                if (velocity != 0f) launch { velocityAnimation.animateTo(0f, velocityAnimationSpec) }
                release()
            }
        }
    }

    private fun updateVelocity() {
        velocityTracker.addPosition(System.currentTimeMillis(), Offset(value, 0f))
        val targetVelocity = velocityTracker.calculateVelocity().x / (valueRange.endInclusive - valueRange.start)
        animationScope.launch { velocityAnimation.animateTo(targetVelocity, velocityAnimationSpec) }
    }
}

@SuppressLint("NewApi")
private class InteractiveHighlight(
    val animationScope: CoroutineScope,
    val position: (size: Size, offset: Offset) -> Offset = { _, offset -> offset },
) {
    private val pressProgressAnimationSpec = spring(0.5f, 300f, 0.001f)
    private val positionAnimationSpec = spring(0.5f, 300f, Offset.VisibilityThreshold)
    private val pressProgressAnimation = Animatable(0f, 0.001f)
    private val positionAnimation = Animatable(Offset.Zero, Offset.VectorConverter, Offset.VisibilityThreshold)

    private var startPosition = Offset.Zero

    private val shader = RuntimeShader(
        """
        uniform float2 size;
        layout(color) uniform half4 color;
        uniform float radius;
        uniform float2 position;

        half4 main(float2 coord) {
            float dist = distance(coord, position);
            float intensity = smoothstep(radius, radius * 0.5, dist);
            return color * intensity;
        }"""
    )

    val modifier: Modifier = Modifier.drawWithContent {
        val progress = pressProgressAnimation.value
        if (progress > 0f) {
            drawRect(Color.White.copy(0.06f * progress), blendMode = BlendMode.Plus)
            shader.apply {
                val position = position(size, positionAnimation.value)
                setFloatUniform("size", size.width, size.height)
                setColorUniform("color", Color.White.copy(0.12f * progress).toArgb())
                setFloatUniform("radius", size.minDimension * 1.2f)
                setFloatUniform(
                    "position",
                    position.x.fastCoerceIn(0f, size.width),
                    position.y.fastCoerceIn(0f, size.height),
                )
            }
            drawRect(ShaderBrush(shader), blendMode = BlendMode.Plus)
        }
        drawContent()
    }

    val gestureModifier: Modifier = Modifier.pointerInput(animationScope) {
        inspectDragGestures(
            onDragStart = { down ->
                startPosition = down.position
                animationScope.launch {
                    launch { pressProgressAnimation.animateTo(1f, pressProgressAnimationSpec) }
                    launch { positionAnimation.snapTo(startPosition) }
                }
            },
            onDragEnd = {
                animationScope.launch {
                    launch { pressProgressAnimation.animateTo(0f, pressProgressAnimationSpec) }
                    launch { positionAnimation.animateTo(startPosition, positionAnimationSpec) }
                }
            },
            onDragCancel = {
                animationScope.launch {
                    launch { pressProgressAnimation.animateTo(0f, pressProgressAnimationSpec) }
                    launch { positionAnimation.animateTo(startPosition, positionAnimationSpec) }
                }
            },
        ) { change, _ ->
            animationScope.launch { positionAnimation.snapTo(change.position) }
        }
    }
}

private suspend fun PointerInputScope.inspectDragGestures(
    onDragStart: (down: PointerInputChange) -> Unit = {},
    onDragEnd: (change: PointerInputChange) -> Unit = {},
    onDragCancel: () -> Unit = {},
    onDrag: (change: PointerInputChange, dragAmount: Offset) -> Unit,
) {
    awaitEachGesture {
        val initialDown = awaitFirstDown(false, PointerEventPass.Initial)
        val down = awaitFirstDown(false)
        onDragStart(down)
        onDrag(initialDown, Offset.Zero)
        val upEvent = drag(pointerId = initialDown.id, onDrag = { onDrag(it, it.positionChange()) })
        if (upEvent == null) onDragCancel() else onDragEnd(upEvent)
    }
}

private suspend inline fun AwaitPointerEventScope.drag(
    pointerId: PointerId,
    onDrag: (PointerInputChange) -> Unit,
): PointerInputChange? {
    val isPointerUp = currentEvent.changes.fastFirstOrNull { it.id == pointerId }?.pressed != true
    if (isPointerUp) return null
    var pointer = pointerId
    while (true) {
        val change = awaitDragOrUp(pointer) ?: return null
        if (change.isConsumed) return null
        if (change.changedToUpIgnoreConsumed()) return change
        onDrag(change)
        pointer = change.id
    }
}

private suspend inline fun AwaitPointerEventScope.awaitDragOrUp(pointerId: PointerId): PointerInputChange? {
    var pointer = pointerId
    while (true) {
        val event = awaitPointerEvent()
        val dragEvent = event.changes.fastFirstOrNull { it.id == pointer } ?: return null
        if (dragEvent.changedToUpIgnoreConsumed()) {
            val otherDown = event.changes.fastFirstOrNull { it.pressed } ?: return dragEvent
            pointer = otherDown.id
        } else if (dragEvent.previousPosition != dragEvent.position) {
            return dragEvent
        }
    }
}

/**
 * The docked bar, from Gio470/Bus-tracker's AxManager: full width on the bottom edge with Settings as a
 * tab of its own. It folds like the floating bar, down to one bubble holding the current destination.
 */
@Composable
private fun DockedGlassBottomBar(
    tabs: List<GlassBottomBarTab>,
    selectedIndex: () -> Int,
    onSelected: (Int) -> Unit,
    onSettings: () -> Unit,
    isOnSettings: () -> Boolean,
    colors: GlassBottomBarColors,
    backdrop: Backdrop?,
    isBlurEnabled: Boolean,
    effects: GlassEffects,
    collapse: BarCollapseState? = null,
    onExpand: () -> Unit = {},
    away: Boolean = false,
    /** How far the bar is a page's back row: the surface stays, coming down to that row's height. */
    swap: () -> Float = { 0f },
) {
    val frosted = backdrop != null && isBlurEnabled
    val corner = effects.dockedCornerDp.dp
    // Under the row: the bottom rounding pushed off the screen, and the navigation inset.
    val sunk = corner + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val accent = colors.accent
    // Settings is a destination here, the last in the row.
    val anchor = animateFloatAsState(
        if (isOnSettings()) tabs.size.toFloat() else selectedIndex().toFloat(),
        spring(stiffness = Spring.StiffnessMediumLow),
        label = "dockedFoldAnchor",
    )
    val fold = remember(collapse, tabs.size, isLtr, accent, anchor, away) {
        BarFold(
            count = tabs.size + 1,
            isLtr = isLtr,
            accent = accent,
            progress = { collapse?.progress ?: 0f },
            anchor = { anchor.value },
            marked = { 0f },
            docked = true,
            away = away,
        )
    }

    Box(Modifier.fillMaxWidth().graphicsLayer { translationY = corner.toPx() }) {
        Box(
            Modifier
                .matchParentSize()
                .dockedFoldedSurface(fold, sunk, swap)
                .dockedBarSurface(fold, corner, colors, backdrop, frosted, effects)
        )

        CompositionLocalProvider(LocalBarFold provides fold) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        // Off toward the start as a page comes in from the end, and back the same way.
                        val gone = smoothstep(0f, SwapTabsGone, swap())
                        alpha = 1f - gone
                        translationX = -SwapSlide.toPx() * gone * if (isLtr) 1f else -1f
                    }
                    .padding(top = DockedRowPadding, bottom = DockedRowPadding + sunk),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val onSettingsTab = isOnSettings()
                tabs.forEachIndexed { index, tab ->
                    DockedGlassBottomBarItem(
                        glyph = tab.glyph,
                        label = tab.label,
                        selected = !onSettingsTab && selectedIndex() == index,
                        colors = colors,
                        onClick = { onSelected(index) },
                        index = index,
                    )
                }
                DockedGlassBottomBarItem(
                    glyph = Glyphs.SETTINGS,
                    label = "Settings",
                    selected = onSettingsTab,
                    colors = colors,
                    onClick = onSettings,
                    index = tabs.size,
                )
            }
        }

        if (collapse != null) {
            FoldedBarButton(
                fold = fold,
                description = "Tabs",
                actionLabel = "Show tabs",
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = BarHorizontalPadding)
                    .offset(y = -(sunk + DockedBubbleLift)),
            ) {
                collapse.settle(collapsed = false)
                onExpand()
            }
        }
    }
}

/** One destination in the docked bar: the icon in a pill that grows in when selected, the label under it. */
@Composable
private fun RowScope.DockedGlassBottomBarItem(
    glyph: String,
    label: String,
    selected: Boolean,
    colors: GlassBottomBarColors,
    onClick: () -> Unit,
    index: Int = 0,
) {
    val content by animateColorAsState(
        if (selected) colors.accent else colors.onSurfaceVariant.copy(alpha = 0.45f),
        tween(220),
        label = "dockedItemColor",
    )
    val selection by animateFloatAsState(
        if (selected) 1f else 0f,
        spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow),
        label = "dockedItemSelection",
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        if (pressed) 0.9f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "dockedItemPress",
    )
    val fold = LocalBarFold.current
    val pressable = fold == null || !(fold.folded || fold.away)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .weight(1f)
            .then(
                if (fold != null) {
                    Modifier
                        .graphicsLayer {
                            translationX = with(fold) { shift(index.toFloat(), size.width) }
                            // Down onto the line through the bubble's middle, from the tab's own height.
                            val iconMiddle = DockedItemPadding.toPx() + DockedIconBoxHeight.toPx() / 2f
                            val bubbleMiddle = size.height + DockedRowPadding.toPx() -
                                DockedBubbleLift.toPx() - FabDiameter.toPx() / 2f
                            translationY = (bubbleMiddle - iconMiddle) * fold.settled - with(fold) { rise() } / 2f
                        }
                        .graphicsLayer {
                            val gone = fold.gone(index, fold.fraction)
                            if (gone > 0f) {
                                alpha = 1f - gone
                                val shrunk = lerp(1f, FadingTabScale, gone)
                                scaleX = shrunk
                                scaleY = shrunk
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                            }
                        }
                } else {
                    Modifier
                }
            )
            .clip(RoundedCornerShape(18.dp))
            .then(
                if (pressable) {
                    // The pill is the feedback; a ripple over glass on top of it would be muddy.
                    Modifier.clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
                } else {
                    Modifier.clearAndSetSemantics {}
                }
            )
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .padding(vertical = DockedItemPadding),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(width = 58.dp, height = DockedIconBoxHeight)) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        scaleX = 0.6f + 0.4f * selection
                        alpha = selection * (1f - smoothstep(0f, PillFadeEnd, fold?.fraction ?: 0f))
                    }
                    .clip(CircleShape)
                    .background(colors.accent.copy(alpha = 0.26f))
            )
            Text(
                text = glyph,
                color = content,
                fontSize = 17.sp,
                lineHeight = 17.sp,
                fontFamily = FaSolid,
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    translationY = -1.5.dp.toPx() * selection * (1f - (fold?.settled ?: 0f))
                    val s = 1f + 0.08f * selection
                    scaleX = s
                    scaleY = s
                },
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            color = content,
            fontSize = 11.sp,
            lineHeight = 12.sp,
            maxLines = 1,
            textAlign = TextAlign.Center,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = if (fold != null) {
                Modifier.graphicsLayer {
                    alpha = 1f - smoothstep(0f, LabelFadeEnd, fold.fraction)
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
            } else {
                Modifier
            },
        )
    }
}
