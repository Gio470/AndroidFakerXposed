package dev.gio.androidfakerxposed.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val PRESETS = listOf(
    0xFFE53935,
    0xFFF56A1C,
    0xFFFFB300,
    0xFF43A047,
    0xFF00ACC1,
    0xFF1E88E5,
    0xFF5E35B1,
    0xFFD81B60,
).map { it.toInt() }

internal fun hex(color: Int) = "#%06X".format(color and 0xFFFFFF)

private fun parseHex(text: String): Int? {
    val t = text.trim().removePrefix("#")
    return if (t.length == 6) t.toLongOrNull(16)?.let { (0xFF000000 or it).toInt() } else null
}

private fun hsv(color: Int) = FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) }

/**
 * Colour picker drawer: hue and saturation wheel, brightness, palette style, presets and hex.
 * Reset goes back to the built-in colour.
 */
@Composable
internal fun ColorPaletteDrawer(
    ui: UiSettings,
    dark: Boolean,
    onApply: (color: Int?, style: PaletteStyle) -> Unit,
    dismiss: () -> Unit,
) {
    var color by remember { mutableIntStateOf(ui.customColor ?: PRESETS[0]) }
    var style by remember { mutableStateOf(ui.paletteStyle) }
    var hexText by remember { mutableStateOf(hex(color)) }
    val c = MaterialTheme.colorScheme
    fun pick(next: Int, fromHex: Boolean = false) {
        color = next
        if (!fromHex) hexText = hex(next)
    }
    Drawer(
        dismiss,
        "Color Palette",
        "Left: the colour you picked. Right: the accent colour it creates.",
        actions = {
            FakerButton(
                "Reset",
                { onApply(null, PaletteStyle.AUTO) },
                Modifier.weight(1f),
                kind = ButtonKind.OUTLINED,
                medium = true,
            )
            FakerButton("Apply", { onApply(color, style) }, Modifier.weight(1f), medium = true)
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Swatch(Color(color))
            Swatch(Palette.previewPrimary(color, dark, style))
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            ColorWheel(color) { pick(it) }
        }
        SectionLabel("Brightness")
        FakerSlider(hsv(color)[2], { v -> pick(android.graphics.Color.HSVToColor(hsv(color).also { it[2] = v })) })
        SectionLabel("Style")
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PaletteStyle.entries.forEach { option ->
                val on = option == style
                Text(
                    option.label,
                    Modifier
                        .clip(RoundedCornerShape(if (on) 16.dp else 24.dp))
                        .background(if (on) c.primary else c.surfaceContainerHighest)
                        .clickable { style = option }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    color = if (on) c.onPrimary else c.onSurface,
                    fontSize = 14.sp,
                    fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Medium,
                )
            }
        }
        SectionLabel("Presets")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PRESETS.forEach { preset ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clip(CircleShape)
                        .background(Color(preset))
                        .border(1.dp, Color.White, CircleShape)
                        .clickable { pick(preset) }
                )
            }
        }
        SectionLabel("Hex")
        OutlinedTextField(
            hexText,
            { text ->
                hexText = text.take(7)
                parseHex(text)?.let { pick(it, fromHex = true) }
            },
            Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            placeholder = { Text("#RRGGBB") },
        )
    }
}

@Composable
private fun Swatch(color: Color) {
    Box(
        Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(color)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        Modifier.padding(top = 16.dp, bottom = 6.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** Hue around the rim, saturation outward from the centre, darkened by the colour's brightness. */
@Composable
private fun ColorWheel(color: Int, onColor: (Int) -> Unit) {
    val current by rememberUpdatedState(hsv(color))
    val emit by rememberUpdatedState(onColor)
    fun select(position: Offset, size: Float) {
        val r = size / 2f
        val dx = position.x - r
        val dy = position.y - r
        val hue = ((Math.toDegrees(atan2(dy, dx).toDouble()) + 360.0) % 360.0).toFloat()
        val saturation = (hypot(dx, dy) / r).coerceIn(0f, 1f)
        emit(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, current[2])))
    }
    val rainbow = remember {
        (0..6).map { Color(android.graphics.Color.HSVToColor(floatArrayOf(it * 60f % 360f, 1f, 1f))) }
    }
    Canvas(
        Modifier
            .size(232.dp)
            .pointerInput(Unit) { detectTapGestures { select(it, size.width.toFloat()) } }
            .pointerInput(Unit) { detectDragGestures { change, _ -> select(change.position, size.width.toFloat()) } }
    ) {
        val r = min(size.width, size.height) / 2f
        drawCircle(Brush.sweepGradient(rainbow), r)
        drawCircle(Brush.radialGradient(listOf(Color.White, Color.Transparent), center, r), r)
        drawCircle(Color.Black.copy(alpha = 1f - current[2]), r)
        val angle = Math.toRadians(current[0].toDouble())
        val at = Offset(
            center.x + (current[1] * r * cos(angle)).toFloat(),
            center.y + (current[1] * r * sin(angle)).toFloat(),
        )
        drawCircle(Color(color), 11.dp.toPx(), at)
        drawCircle(Color.White, 11.dp.toPx(), at, style = Stroke(3.dp.toPx()))
    }
}

/** Percent label for 0..1 values. */
internal fun percent(value: Float) = "${(value * 100).roundToInt()}%"
