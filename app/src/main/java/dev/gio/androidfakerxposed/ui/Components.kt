package dev.gio.androidfakerxposed.ui

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Material 3 Expressive shapes as polar outlines with [lobes] bumps of relative [depth]. */
internal enum class Cookie(private val lobes: Int, private val depth: Float) {
    CIRCLE(1, 0f),
    COOKIE_12(12, 0.045f),
    COOKIE_9(9, 0.07f),
    COOKIE_4(4, 0.11f),
    SOFT_BURST(10, 0.10f),
    PENTAGON(5, 0.055f),
    PILL(2, 0.16f),
    SUNNY(8, 0.06f),
    CLOVER(4, 0.2f),
    FLOWER(6, 0.12f);

    fun radius(theta: Float) = (1f + depth * cos(lobes * theta)) / (1f + depth)

    companion object {
        private val ICON_SHAPES = entries.filter { it != CIRCLE }

        fun forGlyph(glyph: String) = ICON_SHAPES[Math.floorMod(glyph.hashCode(), ICON_SHAPES.size)]
    }
}

/** [shape] blended [morph] of the way from a circle (0 = circle, 1 = full shape). */
internal class CookieShape(
    private val shape: Cookie,
    private val morph: Float = 1f,
    private val rotation: Float = 0.3f,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = min(size.width, size.height) / 2f
        val cx = size.width / 2f
        val cy = size.height / 2f
        val path = Path()
        for (i in 0..120) {
            val theta = i / 120f * (2 * PI).toFloat()
            val radius = r * (1f + (shape.radius(theta) - 1f) * morph)
            val x = cx + radius * cos(theta + rotation)
            val y = cy + radius * sin(theta + rotation)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

@Composable
internal fun Glyph(glyph: String, size: TextUnit, color: Color, modifier: Modifier = Modifier) {
    Text(
        glyph,
        modifier,
        color = color,
        fontSize = size,
        lineHeight = size,
        fontFamily = FaSolid,
        textAlign = TextAlign.Center,
    )
}

internal enum class SpringRole { Scale, Button }

@Composable
internal fun <T> motionSpec(role: SpringRole, pressing: Boolean): AnimationSpec<T> =
    when (LocalUi.current.effectiveMotion) {
        Motion.OFF -> snap()
        Motion.Q_BOUNCY -> when {
            !pressing -> spring(0.38f, 620f)
            role == SpringRole.Scale -> spring(0.32f, 700f)
            else -> spring(0.36f, 560f)
        }
        Motion.SOFT -> when {
            !pressing -> spring(1f, 650f)
            role == SpringRole.Scale -> spring(0.72f, 650f)
            else -> spring(0.78f, 430f)
        }
    }

/** The background cards blur and show through. Null below Android 12. */
internal val LocalCardBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** [fill] at 35% over the blurred backdrop, or opaque when card blur is off or unsupported. */
@Composable
internal fun Modifier.cardSurface(fill: Color, shape: Shape): Modifier {
    val backdrop = LocalCardBackdrop.current
    val blur = LocalUi.current.cardBlur
    return if (backdrop != null && blur > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        drawPlainBackdrop(
            backdrop,
            shape = { shape },
            effects = { blur(32.dp.toPx() * blur) },
            onDrawSurface = { drawRect(fill.copy(alpha = 0.35f)) },
        )
    } else {
        clip(shape).background(fill)
    }
}

/** Shrinks to [base] while pressed; Q-bouncy presses deeper. */
@Composable
internal fun Modifier.pressScale(source: InteractionSource, base: Float): Modifier {
    val isPressed by source.collectIsPressedAsState()
    val target = when (LocalUi.current.effectiveMotion) {
        Motion.OFF -> 1f
        Motion.Q_BOUNCY -> 1f - (1f - base) * 1.7f
        Motion.SOFT -> base
    }
    val scale by animateFloatAsState(
        if (isPressed) target else 1f,
        motionSpec(SpringRole.Scale, isPressed),
        label = "press",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Morphs from a grey circle (off) into [shape] filled with primary, or tertiary (on). */
@Composable
internal fun ShapeIcon(
    glyph: String,
    on: Boolean,
    size: Dp,
    modifier: Modifier = Modifier,
    shape: Cookie = Cookie.COOKIE_9,
    tertiary: Boolean = false,
) {
    val morph by animateFloatAsState(if (on) 1f else 0f, motionSpec(SpringRole.Button, on), label = "morph")
    val c = MaterialTheme.colorScheme
    val tone = morph.coerceIn(0f, 1f)
    val fill = if (tertiary) c.tertiary else c.primary
    val ink = if (tertiary) c.onTertiary else c.onPrimary
    Box(
        modifier
            .size(size)
            .clip(CookieShape(shape, morph))
            .background(lerp(c.surfaceContainerHighest, fill, tone)),
        contentAlignment = Alignment.Center,
    ) {
        Glyph(glyph, with(LocalDensity.current) { (size * 0.4f).toSp() }, lerp(c.onSurfaceVariant, ink, tone))
    }
}

@Composable
internal fun FakerSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    glyph: String = Glyphs.POWER,
    enabled: Boolean = true,
) {
    val c = MaterialTheme.colorScheme
    val view = LocalView.current
    Switch(
        checked,
        {
            // After the change, so turning sounds or vibration on is heard and felt at once.
            onCheckedChange(it)
            Feedback.toggle(view, it)
        },
        modifier,
        enabled = enabled,
        thumbContent = if (checked) {
            { Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) { Glyph(glyph, 11.sp, c.primary) } }
        } else {
            null
        },
        colors = SwitchDefaults.colors(
            checkedThumbColor = c.onPrimary,
            checkedTrackColor = c.primary,
            checkedBorderColor = c.primary,
            uncheckedThumbColor = c.outline,
            uncheckedTrackColor = c.surfaceContainerHighest,
            uncheckedBorderColor = c.outline,
        ),
    )
}

internal enum class CardSize { HALF, WIDE, HERO }

/**
 * A card with a switch is "off" while unchecked: grey, labelled "Off" and not clickable. Cards with a
 * [group] sit under its label; [shape] and [tertiary] style the icon.
 */
internal data class CardItem(
    val glyph: String,
    val title: String,
    val status: String,
    val size: CardSize = CardSize.HALF,
    val checked: Boolean? = null,
    val onCheckedChange: (Boolean) -> Unit = {},
    val onClick: (() -> Unit)? = null,
    val extra: (@Composable () -> Unit)? = null,
    val key: String = title,
    val group: String? = null,
    val shape: Cookie = Cookie.COOKIE_9,
    val tertiary: Boolean = false,
)

@Composable
private fun ExpressiveCard(item: CardItem, shape: Shape, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val view = LocalView.current
    val on = item.checked ?: true
    val wide = item.size != CardSize.HALF
    val hero = item.size == CardSize.HERO
    val fill by animateColorAsState(if (on) Faker.extras.tinted else c.surfaceContainer, tween(220), label = "fill")
    val source = remember { MutableInteractionSource() }
    val onClick = item.onClick
    Box(
        modifier
            .pressScale(source, 0.96f)
            .cardSurface(fill, shape)
            .clip(shape)
            .then(
                if (onClick != null && on) {
                    Modifier.clickable(source, ripple(color = c.onSurface)) {
                        Feedback.tap(view)
                        onClick()
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        // In a matchParentSize box so the oversized watermark never sets the card's height.
        Box(Modifier.matchParentSize()) {
            Glyph(
                item.glyph,
                140.sp,
                c.onSurface.copy(alpha = 0.05f),
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(160.dp)
                    .offset(24.dp, 24.dp)
                    .alpha(if (on) 1f else 0.6f),
            )
        }
        val pad = if (hero) 18.dp else 16.dp
        val badge = if (hero) 56.dp else 48.dp
        val title = @Composable {
            Text(
                item.title,
                color = c.onSurface,
                fontSize = if (hero) 22.sp else 17.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.01).em,
                maxLines = if (wide) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (on) item.status else "Off",
                Modifier.padding(top = 3.dp),
                color = if (on) c.onPrimaryContainer else c.onSurfaceVariant,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val trailing = @Composable {
            when {
                item.checked != null -> FakerSwitch(item.checked, item.onCheckedChange, glyph = item.glyph)
                item.onClick != null -> Glyph(Glyphs.CHEVRON, 15.sp, c.onSurfaceVariant)
            }
        }
        if (wide) {
            Column(Modifier.fillMaxWidth().padding(pad)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ShapeIcon(item.glyph, on, badge, shape = item.shape, tertiary = item.tertiary)
                    Column(Modifier.weight(1f).padding(start = 14.dp, end = 10.dp)) { title() }
                    trailing()
                }
                if (on && item.extra != null) Box(Modifier.padding(top = 14.dp)) { item.extra.invoke() }
            }
        } else {
            Column(Modifier.fillMaxWidth().height(164.dp).padding(pad)) {
                Row(verticalAlignment = Alignment.Top) {
                    ShapeIcon(item.glyph, on, badge, shape = item.shape, tertiary = item.tertiary)
                    Spacer(Modifier.weight(1f))
                    trailing()
                }
                Spacer(Modifier.weight(1f))
                title()
            }
        }
    }
}

/**
 * Half cards pair up two to a row; wide and hero cards take a full row. Cards with a group are laid out
 * under its label, each group one connected block: large corners outside, small ones where cards meet.
 */
@Composable
internal fun CardGrid(items: List<CardItem>, modifier: Modifier = Modifier) {
    val groups = items.groupBy { it.group }
    Column(modifier.padding(bottom = 8.dp)) {
        groups.forEach { (label, members) ->
            if (label != null) GroupLabel(label)
            CardBlock(members)
        }
    }
}

@Composable
private fun CardBlock(items: List<CardItem>) {
    val rows = mutableListOf<List<CardItem>>()
    var pending: CardItem? = null
    for (item in items) {
        val waiting = pending
        if (item.size != CardSize.HALF) {
            waiting?.let { rows += listOf(it) }
            pending = null
            rows += listOf(item)
        } else if (waiting == null) {
            pending = item
        } else {
            rows += listOf(waiting, item)
            pending = null
        }
    }
    pending?.let { rows += listOf(it) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEachIndexed { r, row ->
            val first = r == 0
            val last = r == rows.lastIndex
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEachIndexed { i, item ->
                    val left = i == 0
                    val right = i == row.lastIndex
                    fun corner(outside: Boolean) = if (outside) 28.dp else 8.dp
                    val shape = RoundedCornerShape(
                        corner(first && left),
                        corner(first && right),
                        corner(last && right),
                        corner(last && left),
                    )
                    // A lone half card stretches into a wide one.
                    val shown = if (row.size == 1 && item.size == CardSize.HALF) item.copy(size = CardSize.WIDE) else item
                    key(item.key) { ExpressiveCard(shown, shape, Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
internal fun PageTitle(text: String) {
    Text(
        text,
        Modifier.padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 24.dp),
        style = MaterialTheme.typography.headlineLarge,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
internal fun Chip(glyph: String, text: String) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.surfaceContainerHigh)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(glyph, 12.sp, c.primary)
        Spacer(Modifier.width(7.dp))
        Text(text, color = c.onSurface, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
internal fun ChipRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .padding(start = 2.dp, bottom = 4.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
internal fun GroupLabel(text: String, first: Boolean = false) {
    Text(
        text.uppercase(),
        Modifier.padding(start = 6.dp, top = if (first) 4.dp else 18.dp, bottom = 9.dp),
        color = MaterialTheme.colorScheme.primary,
        fontSize = 13.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.05.em,
    )
}

@Composable
internal fun SettingsHeader(text: String) {
    Text(
        text,
        Modifier.padding(start = 8.dp, top = 16.dp, end = 8.dp, bottom = 12.dp),
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** A row's place in its group; keeps [index] and [connected] so [rowGap] can read them. */
internal class RowShape(val index: Int, count: Int, val connected: Boolean) :
    Shape by rowCorners(index, count, connected)

private fun rowCorners(index: Int, count: Int, connected: Boolean): Shape {
    val inner = if (connected) 0.dp else 4.dp
    val top = if (index == 0) 24.dp else inner
    val bottom = if (index == count - 1) 24.dp else inner
    return RoundedCornerShape(top, top, bottom, bottom)
}

/** Connected rows read as one card with square seams; separate rows get 4dp corners. */
@Composable
internal fun rowShape(index: Int, count: Int) = RowShape(index, count, LocalUi.current.connected)

/** The 2dp gap above a separate (unconnected) row. */
internal fun Modifier.rowGap(shape: Shape) =
    if (shape is RowShape && !shape.connected && shape.index > 0) padding(top = 2.dp) else this

@Composable
private fun GlyphBadge(glyph: String) {
    val c = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(40.dp)
            .clip(CookieShape(Cookie.forGlyph(glyph)))
            .background(c.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Glyph(glyph, 16.sp, c.onSecondaryContainer)
    }
}

@Composable
internal fun SettingRow(
    title: String,
    shape: Shape,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    glyph: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    supportingMono: Boolean = false,
    titleLines: Int = 1,
    clickFeedback: Boolean = true,
) {
    val c = MaterialTheme.colorScheme
    val view = LocalView.current
    val source = remember { MutableInteractionSource() }
    val hasIcon = glyph != null || leading != null
    Row(
        modifier
            .rowGap(shape)
            .fillMaxWidth()
            .pressScale(source, 0.985f)
            .cardSurface(Faker.extras.row, shape)
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(source, ripple(color = c.onSurface)) {
                        if (clickFeedback) Feedback.tap(view)
                        onClick()
                    }
                } else {
                    Modifier
                },
            )
            .heightIn(min = if (supporting != null) 72.dp else 56.dp)
            .padding(horizontal = 16.dp, vertical = if (hasIcon) 8.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            leading != null -> {
                leading()
                Spacer(Modifier.width(16.dp))
            }
            glyph != null -> {
                GlyphBadge(glyph)
                Spacer(Modifier.width(16.dp))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = c.onSurface,
                maxLines = titleLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (supporting != null) {
                Text(
                    supporting,
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.onSurface.copy(alpha = 0.75f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = if (supportingMono) FontFamily.Monospace else null,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(16.dp))
            trailing()
        }
    }
}

internal enum class ButtonKind { FILLED, TONAL, OUTLINED, TEXT, DANGER }

/** Pill button whose corners tighten while pressed. */
@Composable
internal fun FakerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.FILLED,
    glyph: String? = null,
    enabled: Boolean = true,
    medium: Boolean = false,
    sidePadding: Dp = 24.dp,
) {
    val c = MaterialTheme.colorScheme
    val (fill, ink) = when (kind) {
        ButtonKind.FILLED -> c.primary to c.onPrimary
        ButtonKind.TONAL -> c.secondaryContainer to c.onSecondaryContainer
        ButtonKind.OUTLINED -> Color.Transparent to c.onSurfaceVariant
        ButtonKind.TEXT -> Color.Transparent to c.primary
        ButtonKind.DANGER -> c.errorContainer to c.onErrorContainer
    }
    val height = if (medium) 56.dp else 40.dp
    val view = LocalView.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val corner by animateDpAsState(
        if (pressed) (if (medium) 12.dp else 8.dp) else height / 2,
        motionSpec(SpringRole.Button, pressed),
        label = "corner",
    )
    val shape = RoundedCornerShape(corner)
    Row(
        modifier
            .alpha(if (enabled) 1f else 0.38f)
            .heightIn(min = 48.dp)
            .padding(vertical = (48.dp - height).coerceAtLeast(0.dp) / 2)
            .height(height)
            .widthIn(min = 58.dp)
            .clip(shape)
            .background(fill)
            .then(if (kind == ButtonKind.OUTLINED) Modifier.border(1.dp, c.outlineVariant, shape) else Modifier)
            .clickable(source, ripple(color = ink), enabled = enabled) {
                Feedback.tap(view)
                onClick()
            }
            .padding(horizontal = if (kind == ButtonKind.TEXT) 12.dp else sidePadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (glyph != null) {
            Glyph(glyph, 14.sp, ink)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text,
            color = ink,
            style = if (medium) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
            maxLines = 1,
        )
    }
}

internal class Choice(val label: String, val glyph: String? = null)

/**
 * Options that all have icons become morphing shape buttons; otherwise they share a track with a
 * liquid blob that follows the selection.
 */
@Composable
internal fun ChoiceGroup(options: List<Choice>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val view = LocalView.current
    val pick: (Int) -> Unit = {
        if (it != selected) Feedback.tick(view)
        onSelect(it)
    }
    if (options.all { it.glyph != null }) {
        ShapeButtons(options, selected, pick, modifier)
    } else {
        LiquidTrack(options.map { it.label }, selected, pick, modifier)
    }
}

private val bouncy = spring<Float>(0.55f, 380f)

@Composable
private fun ShapeButtons(options: List<Choice>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val shapes = listOf(Cookie.COOKIE_9, Cookie.SUNNY, Cookie.CLOVER, Cookie.FLOWER)
    val crowded = options.size >= 4
    Row(
        modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.Bottom,
    ) {
        options.forEachIndexed { i, option ->
            val on = i == selected
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val size by animateDpAsState(
                if (on) (if (crowded) 76.dp else 88.dp) else (if (crowded) 58.dp else 68.dp),
                spring(0.55f, 380f),
                label = "size",
            )
            val spin by animateFloatAsState(if (on) 1.05f else 0f, bouncy, label = "spin")
            val squash by animateFloatAsState(if (pressed) 0.9f else 1f, bouncy, label = "press")
            val fill by animateColorAsState(if (on) c.primary else c.surfaceContainerHighest, label = "fill")
            val ink by animateColorAsState(if (on) c.onPrimary else c.onSurface, label = "ink")
            Column(
                Modifier.clickable(interaction, null) { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(size)
                        .scale(squash)
                        .clip(CookieShape(shapes[i % shapes.size], 0.35f + 0.65f * min(1f, spin), 0.3f + spin))
                        .background(fill),
                    contentAlignment = Alignment.Center,
                ) {
                    Glyph(option.glyph!!, (size.value * 0.32f).sp, ink)
                }
                Text(
                    option.label,
                    Modifier.padding(top = 8.dp),
                    fontSize = if (crowded) 12.5.sp else 14.sp,
                    fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold,
                    color = if (on) c.onSurface else c.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun LiquidTrack(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    val c = MaterialTheme.colorScheme
    val head = remember { Animatable(selected.toFloat()) }
    val tail = remember { Animatable(selected.toFloat()) }
    LaunchedEffect(selected) {
        launch { head.animateTo(selected.toFloat(), spring(0.62f, 420f)) }
        launch { tail.animateTo(selected.toFloat(), spring(0.9f, 90f)) }
    }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(c.surfaceContainerLowest),
    ) {
        val cell = with(LocalDensity.current) { maxWidth.toPx() } / labels.size
        val inset = with(LocalDensity.current) { 4.dp.toPx() }
        Canvas(Modifier.fillMaxSize()) {
            val h = size.height - inset * 2
            val r = h / 2
            val y = size.height / 2
            val headX = cell * (head.value + 0.5f)
            val tailX = cell * (tail.value + 0.5f)
            val w = cell - inset * 2
            drawRoundRect(c.primary, Offset(headX - w / 2, inset), Size(w, h), CornerRadius(r, r))
            val dist = abs(headX - tailX)
            if (dist > 1f) {
                // The tail lags as a shrinking drop, joined to the head by a neck that thins as it stretches.
                val stretch = min(1f, dist / cell)
                val rt = r * (0.92f - 0.42f * stretch)
                drawCircle(c.primary, rt, Offset(tailX, y))
                val neck = (rt * 0.55f) * (1f - 0.5f * stretch) + inset * 0.5f
                val mid = (headX + tailX) / 2
                drawPath(
                    Path().apply {
                        moveTo(tailX, y - rt * 0.85f)
                        quadraticTo(mid, y - neck, headX, y - r * 0.85f)
                        lineTo(headX, y + r * 0.85f)
                        quadraticTo(mid, y + neck, tailX, y + rt * 0.85f)
                        close()
                    },
                    c.primary,
                )
            }
        }
        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { i, label ->
                val over = (1f - abs(head.value - i)).coerceIn(0f, 1f)
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable(remember { MutableInteractionSource() }, null) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        Modifier.padding(horizontal = 6.dp),
                        color = lerp(c.onSurfaceVariant, c.onPrimary, over),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun DrawerOption(label: String, glyph: String? = null, supporting: String? = null, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val view = LocalView.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable {
                Feedback.tap(view)
                onClick()
            }
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) {
            GlyphBadge(glyph)
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = c.onSurface)
            if (supporting != null) {
                Text(supporting, style = MaterialTheme.typography.bodyMedium, color = c.onSurface.copy(alpha = 0.75f))
            }
        }
        Glyph(Glyphs.CHEVRON, 15.sp, c.onSurfaceVariant)
    }
}

@Composable
internal fun Caption(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val c = MaterialTheme.colorScheme
    TextField(
        value,
        onValueChange,
        modifier.fillMaxWidth(),
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        placeholder = { Text(placeholder) },
        leadingIcon = { Glyph(Glyphs.SEARCH, 15.sp, c.onSurfaceVariant) },
        trailingIcon = if (value.isNotEmpty()) {
            {
                IconButton(onClick = { onValueChange("") }) { Glyph(Glyphs.CLOSE, 15.sp, c.onSurfaceVariant) }
            }
        } else {
            null
        },
        colors = TextFieldDefaults.colors(
            focusedContainerColor = c.surfaceContainerHigh,
            unfocusedContainerColor = c.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

/** A row-surface card with an icon header, holding its own controls. */
@Composable
internal fun SettingsBlock(
    label: String,
    glyph: String,
    shape: Shape,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier
            .rowGap(shape)
            .fillMaxWidth()
            .cardSurface(Faker.extras.row, shape)
            .padding(16.dp),
    ) {
        Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphBadge(glyph)
            Spacer(Modifier.width(16.dp))
            Text(label, style = MaterialTheme.typography.titleSmall, color = c.onSurfaceVariant)
        }
        content()
    }
}

@Composable
internal fun FakerSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    enabled: Boolean = true,
) {
    val c = MaterialTheme.colorScheme
    val view = LocalView.current
    val ticker = remember { SliderTicker() }
    Slider(
        value,
        {
            ticker.onValue(view, it, range)
            onValueChange(it)
        },
        modifier.fillMaxWidth(),
        enabled = enabled,
        valueRange = range,
        onValueChangeFinished = ticker::reset,
        colors = SliderDefaults.colors(
            thumbColor = c.primary,
            activeTrackColor = c.primary,
            activeTickColor = c.onPrimary,
            inactiveTrackColor = c.secondaryContainer,
            inactiveTickColor = c.onSecondaryContainer,
        ),
    )
}
