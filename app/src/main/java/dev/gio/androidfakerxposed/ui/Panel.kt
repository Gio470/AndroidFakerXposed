/*
 * The docked panel is adapted from Morphe Manager's DockedPanel and PanelHeader
 * (https://github.com/MorpheApp/morphe-manager, GPL-3.0, Copyright 2026 Morphe).
 */
package dev.gio.androidfakerxposed.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal class PanelSpec(
    val onDismiss: () -> Unit,
    val title: String?,
    val body: String?,
    val dismissible: Boolean,
    val actions: (@Composable RowScope.() -> Unit)?,
    val content: @Composable ColumnScope.() -> Unit,
)

/**
 * Holds the drawers that are open. A [Drawer] can be called from anywhere on a screen, but it is drawn by
 * [PanelLayer] at the top of the window, so it covers the bars and can blur what is behind it.
 */
internal class PanelHost {
    class Entry internal constructor(spec: PanelSpec) {
        internal var spec by mutableStateOf(spec)
        internal val visible = MutableTransitionState(false)
    }

    internal val entries = mutableStateListOf<Entry>()

    internal fun show(entry: Entry) {
        entries += entry
        entry.visible.targetState = true
    }

    /** Starts the slide out; [PanelLayer] drops the entry once it is gone. */
    internal fun hide(entry: Entry) {
        entry.visible.targetState = false
    }
}

internal val LocalPanelHost = staticCompositionLocalOf<PanelHost?> { null }

/**
 * A drawer docked to the bottom edge: a title with a close button, optional body text, content, and actions
 * along the bottom. It closes on back, from the close button, by being drawn down, or by a tap above it.
 */
@Composable
internal fun Drawer(
    onDismiss: () -> Unit,
    title: String? = null,
    body: String? = null,
    dismissible: Boolean = true,
    actions: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    val host = checkNotNull(LocalPanelHost.current) { "Drawer needs a PanelLayer above it" }
    val spec = PanelSpec(onDismiss, title, body, dismissible, actions, content)
    val entry = remember { PanelHost.Entry(spec) }
    SideEffect { entry.spec = spec }
    DisposableEffect(entry) {
        Feedback.pageOpen()
        host.show(entry)
        onDispose { host.hide(entry) }
    }
}

private val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

private val SlideUpEnter =
    slideInVertically(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium)) { it } + fadeIn(tween(180))
private val SlideDownExit = slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(180))

/** How far a back gesture previews the drawer closing. */
private val BackSlide = 96.dp

/** A flick down this fast closes the drawer however little it has moved. */
private val DismissVelocity = 600.dp

/** Draws the open drawers over everything in [BoxScope], blurring [backdrop] behind them where there is one. */
@Composable
internal fun BoxScope.PanelLayer(host: PanelHost, backdrop: Backdrop?) {
    val top = host.entries.lastOrNull { it.visible.targetState }
    if (top != null) {
        // No dim, as in Morphe, but the screen behind does not take taps while a drawer is up.
        Box(
            Modifier
                .matchParentSize()
                .pointerInput(top) {
                    detectTapGestures { if (top.spec.dismissible) top.spec.onDismiss() }
                },
        )
    }
    for (entry in host.entries.toList()) {
        key(entry) {
            AnimatedVisibility(
                entry.visible,
                Modifier.align(Alignment.BottomCenter),
                enter = SlideUpEnter,
                exit = SlideDownExit,
            ) {
                DockedPanel(entry, backdrop)
            }
            LaunchedEffect(entry) {
                snapshotFlow { entry.visible.isIdle && !entry.visible.currentState && !entry.visible.targetState }
                    .first { it }
                host.entries.remove(entry)
            }
        }
    }
}

@Composable
private fun DockedPanel(entry: PanelHost.Entry, backdrop: Backdrop?) {
    val spec = entry.spec
    val c = MaterialTheme.colorScheme
    val dark = Faker.extras.dark
    val open = entry.visible.targetState
    val backProgress = remember { Animatable(0f) }
    val dragOffset = remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()

    PredictiveBackHandler(enabled = open && spec.dismissible) { events ->
        try {
            events.collect { backProgress.snapTo(it.progress) }
            spec.onDismiss()
        } catch (e: CancellationException) {
            scope.launch { backProgress.animateTo(0f) }
            throw e
        }
    }
    // A drawer that cannot be dismissed still keeps back from reaching the screen under it.
    BackHandler(enabled = open && !spec.dismissible) {}

    val surface = c.surface
    val fill = if (backdrop != null) {
        Modifier.drawBackdrop(
            backdrop,
            shape = { SheetShape },
            effects = {
                vibrancy()
                blur(24.dp.toPx())
            },
            onDrawSurface = { drawRect(surface.copy(alpha = 0.55f)) },
        )
    } else {
        Modifier.clip(SheetShape).background(surface)
    }
    val edge = c.outline.copy(alpha = if (dark) 0.4f else 0.6f)

    Box(
        Modifier
            .fillMaxWidth()
            .belowStatusBar()
            .graphicsLayer {
                translationY = dragOffset.floatValue +
                    FastOutSlowInEasing.transform(backProgress.value) * BackSlide.toPx()
            }
            .then(fill)
            .sheetBorder(edge, SheetShape),
    ) {
        CompositionLocalProvider(LocalContentColor provides c.onSurface) {
            Column(
                Modifier
                    .drawnDownBy(dragOffset, enabled = spec.dismissible, onDismiss = spec.onDismiss)
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(bottom = 4.dp),
            ) {
                PanelHandle(visible = spec.dismissible)
                PanelHeader(spec)
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (spec.body != null) {
                        Text(spec.body, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                    }
                    spec.content(this)
                }
                if (spec.actions != null) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        content = spec.actions,
                    )
                }
            }
        }
    }
}

/** Says the drawer can be drawn down. Only drawn: back and the close button reach the same thing. */
@Composable
private fun PanelHandle(visible: Boolean) {
    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
        if (visible) {
            Box(
                Modifier
                    .size(width = 32.dp, height = 4.dp)
                    .background(LocalContentColor.current.copy(alpha = 0.4f), CircleShape),
            )
        } else {
            Spacer(Modifier.height(4.dp))
        }
    }
}

/** The title at the start and a round close button at the end. */
@Composable
private fun PanelHeader(spec: PanelSpec) {
    if (spec.title == null && !spec.dismissible) return
    val c = MaterialTheme.colorScheme
    val dark = Faker.extras.dark
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (spec.title != null) {
                Text(
                    spec.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (spec.dismissible) {
            Box(
                Modifier
                    .padding(start = 8.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(c.surfaceVariant.copy(alpha = if (dark) 0.35f else 0.6f))
                    .clickable(role = Role.Button, onClick = spec.onDismiss)
                    .semantics { contentDescription = "Close" },
                contentAlignment = Alignment.Center,
            ) {
                Glyph(Glyphs.CLOSE, 16.sp, c.onSurface)
            }
        }
    }
}

/** Keeps the drawer under the status bar, so a tall one scrolls its content instead of running under it. */
@Composable
private fun Modifier.belowStatusBar(): Modifier {
    val statusBar = WindowInsets.statusBars
    return layout { measurable, constraints ->
        val room = if (constraints.hasBoundedHeight) {
            val max = (constraints.maxHeight - statusBar.getTop(this)).coerceAtLeast(constraints.minHeight)
            constraints.copy(maxHeight = max)
        } else {
            constraints
        }
        val placeable = measurable.measure(room)
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
}

/**
 * Lets the drawer be drawn down with the finger wherever nothing inside takes the drag. Past half its height
 * or on a flick it closes; otherwise it settles back.
 */
@Composable
private fun Modifier.drawnDownBy(offset: MutableFloatState, enabled: Boolean, onDismiss: () -> Unit): Modifier {
    val flick = with(LocalDensity.current) { DismissVelocity.toPx() }
    var height by remember { mutableIntStateOf(0) }
    val dragState = rememberDraggableState { delta ->
        offset.floatValue = (offset.floatValue + delta).coerceIn(0f, height.toFloat())
    }
    return onSizeChanged { height = it.height }
        .draggable(
            state = dragState,
            orientation = Orientation.Vertical,
            enabled = enabled,
            onDragStopped = { velocity ->
                if (offset.floatValue > height / 2f || velocity > flick) {
                    onDismiss()
                } else {
                    dragState.drag {
                        animate(offset.floatValue, 0f) { value, _ -> dragBy(value - offset.floatValue) }
                    }
                }
            },
        )
}

/** A 1dp edge around [shape] except along its bottom, which sits on the edge of the screen. */
private fun Modifier.sheetBorder(color: Color, shape: Shape): Modifier = drawWithCache {
    val stroke = 1.dp.toPx()
    val path = Path().apply {
        val inset = Size(size.width - stroke, size.height - stroke)
        val outline = shape.createOutline(inset, layoutDirection, this@drawWithCache)
        addOutline(outline)
        translate(Offset(stroke / 2, stroke / 2))
    }
    onDrawWithContent {
        drawContent()
        clipRect(bottom = size.height - stroke) { drawPath(path, color, style = Stroke(stroke)) }
    }
}
