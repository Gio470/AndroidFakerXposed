/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-manager
 */

package dev.gio.androidfakerxposed.ui.backgrounds

import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import kotlin.math.ceil
import kotlin.random.Random

private val RANDOM_GLYPHS = listOf(
    '0', '1', '0', '1', '0', '1',
    'A', 'B', 'C', 'D', 'E', 'F',
    '2', '3', '4', '5', '6', '7', '8', '9',
    ':', ';', '/', '<', '>'
)

private val PHRASES = listOf(
    "USE MORPHE",
    "NO ADS",
    "WAKE UP",
    "PATCHED"
)

private const val PHRASE_CHANCE = 0.12f

private val ATLAS_CHARS: List<Char> =
    (RANDOM_GLYPHS + PHRASES.flatMap { it.toList() }).filter { it != ' ' }.distinct()

private val ATLAS_INDEX: Map<Char, Int> =
    ATLAS_CHARS.withIndex().associate { (index, char) -> char to index }

private val RANDOM_GLYPH_INDICES: IntArray =
    RANDOM_GLYPHS.map { ATLAS_INDEX.getValue(it) }.toIntArray()

private const val BLANK = -1

private val BRAND_START = Color(0xFF1E5AA8)
private val BRAND_END = Color(0xFF00AFAE)

private val GLYPH_SIZE = 14.dp

private const val COLUMN_STEP_RATIO = 1f
private const val ROW_STEP_RATIO = 1.02f

private const val TAIL_CELLS = 26

private const val STREAMS_PER_COLUMN = 2
private const val EXTRA_STREAM_CHANCE = 0.45f

private const val MUTATION_INTERVAL_MS = 90f

private const val ALPHA_BANDS = 16

private const val CYCLE_MS = 120000f
private const val CYCLE_FADE_MS = 1500f

/** Falling columns of code glyphs, blitted from a pre-rendered glyph atlas. */
@Composable
fun MatrixBackground(modifier: Modifier = Modifier, enableParallax: Boolean = true) {
    val isDarkTheme = MaterialTheme.colorScheme.background.isDarkBackground()
    val maxAlpha = if (isDarkTheme) 0.85f else 0.5f

    val parallaxState = rememberParallaxState(enableParallax, sensitivity = 0.15f)

    val density = LocalDensity.current
    val glyphPx = with(density) { GLYPH_SIZE.toPx() }
    val columnStep = glyphPx * COLUMN_STEP_RATIO
    val rowStep = glyphPx * ROW_STEP_RATIO

    val atlas = remember(glyphPx) { GlyphAtlas(glyphPx) }
    val glyphPaint = remember { android.graphics.Paint().apply { isFilterBitmap = true } }
    val source = remember { Rect() }
    val destination = remember { RectF() }

    val animatedTime = rememberAnimatedTime()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val columnCount = (with(density) { maxWidth.toPx() } / columnStep).toInt().coerceAtLeast(1)
        val rowCount = (with(density) { maxHeight.toPx() } / rowStep).toInt().coerceAtLeast(1)

        val columns = remember(columnCount, rowCount) {
            List(columnCount) { index ->
                MatrixColumn(
                    seed = Random.nextInt(),
                    dimmed = index % 3 == 0,
                    streams = buildList {
                        repeat(STREAMS_PER_COLUMN) { add(randomStream()) }
                        if (Random.nextFloat() < EXTRA_STREAM_CHANCE) add(randomStream())
                    }
                )
            }
        }

        val tints = remember(columnCount, isDarkTheme) { ColumnTints(columnCount, isDarkTheme) }

        val batches = remember(columns) {
            ColumnBatches(columns.maxOf { column -> column.streams.sumOf { it.tail } })
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val tiltX = parallaxState.tiltX.value
            val tiltY = parallaxState.tiltY.value
            val globalTime = animatedTime.value % CYCLE_MS

            val cycleFade = when {
                globalTime < CYCLE_FADE_MS -> globalTime / CYCLE_FADE_MS
                globalTime > CYCLE_MS - CYCLE_FADE_MS -> (CYCLE_MS - globalTime) / CYCLE_FADE_MS
                else -> 1f
            }

            val mutationTick = (globalTime / MUTATION_INTERVAL_MS).toInt()
            val travel = rowCount + TAIL_CELLS * 2
            val parallaxX = tiltX * 40f
            val parallaxY = tiltY * 40f
            val half = atlas.cell / 2f

            drawIntoCanvas { canvas ->
                columns.forEachIndexed { columnIndex, column ->
                    val x = columnIndex * columnStep + columnStep / 2f + parallaxX
                    batches.clear()

                    column.streams.forEach { stream ->
                        val depthAlpha = if (column.dimmed && stream.phrase == null) 0.6f else 1f
                        val head = (globalTime * stream.fallSpeed + stream.phase * travel) % travel

                        for (offset in 0 until stream.tail) {
                            val alpha = (stream.fadeAt(offset) * depthAlpha * maxAlpha * cycleFade).coerceIn(0f, 1f)
                            if (alpha < 0.02f) break

                            val row = head.toInt() - offset
                            if (row !in 0..rowCount) continue

                            val glyph = stream.phraseGlyphAt(offset)
                                ?: RANDOM_GLYPH_INDICES[column.randomGlyphAt(row, mutationTick)]
                            if (glyph == BLANK) continue

                            val centerY = row * rowStep + rowStep / 2f + parallaxY

                            if (offset == 0) {
                                glyphPaint.colorFilter = tints.filterFor(columnIndex, head = true)
                                glyphPaint.alpha = (alpha * 255).toInt()
                                atlas.selectGlyph(glyph, source)
                                destination.set(x - half, centerY - half, x + half, centerY + half)
                                canvas.nativeCanvas.drawBitmap(atlas.bitmap, source, destination, glyphPaint)
                            } else {
                                batches.add(alphaBandOf(alpha), glyph, centerY)
                            }
                        }
                    }

                    glyphPaint.colorFilter = tints.filterFor(columnIndex, head = false)

                    for (band in 0 until ALPHA_BANDS) {
                        val count = batches.countAt(band)
                        if (count == 0) continue

                        glyphPaint.alpha = bandAlpha(band)
                        val glyphs = batches.glyphsAt(band)
                        val centers = batches.centersAt(band)

                        for (index in 0 until count) {
                            atlas.selectGlyph(glyphs[index], source)
                            val centerY = centers[index]
                            destination.set(x - half, centerY - half, x + half, centerY + half)
                            canvas.nativeCanvas.drawBitmap(atlas.bitmap, source, destination, glyphPaint)
                        }
                    }
                }
            }
        }
    }
}

/** One falling run of glyphs; a stream with a [phrase] spells it out instead of random code. */
private class MatrixStream(
    val phase: Float,
    val fallSpeed: Float,
    val tail: Int,
    val phrase: IntArray? = null
) {
    fun phraseGlyphAt(offset: Int): Int? = phrase?.get(phrase.size - 1 - offset)

    fun fadeAt(offset: Int): Float {
        val progress = offset.toFloat() / tail
        return if (phrase == null) (1f - progress) * (1f - progress) else 1f - progress * 0.4f
    }
}

private fun randomStream(): MatrixStream {
    val phrase = if (Random.nextFloat() < PHRASE_CHANCE) PHRASES.random().toAtlasIndices() else null

    return MatrixStream(
        phase = Random.nextFloat(),
        fallSpeed = if (phrase != null) {
            0.002f + Random.nextFloat() * 0.002f
        } else {
            0.004f + Random.nextFloat() * 0.007f
        },
        tail = phrase?.size
            ?: (TAIL_CELLS * (0.45f + Random.nextFloat() * 0.75f)).toInt().coerceAtLeast(4),
        phrase = phrase
    )
}

private fun String.toAtlasIndices() = IntArray(length) { ATLAS_INDEX[this[it]] ?: BLANK }

/** One column of rain; its glyphs are hashed from the seed, row and tick rather than stored. */
private class MatrixColumn(
    val seed: Int,
    val dimmed: Boolean,
    val streams: List<MatrixStream>
) {
    fun randomGlyphAt(row: Int, tick: Int): Int {
        val hash = (seed * 73856093) xor (row * 19349663) xor (tick * 83492791)
        return (hash and Int.MAX_VALUE) % RANDOM_GLYPH_INDICES.size
    }
}

/** Per-frame buffer of a column's glyphs, grouped by alpha band so each band shares one paint. */
private class ColumnBatches(capacity: Int) {
    private val glyphs = Array(ALPHA_BANDS) { IntArray(capacity) }
    private val centers = Array(ALPHA_BANDS) { FloatArray(capacity) }
    private val counts = IntArray(ALPHA_BANDS)

    fun clear() = counts.fill(0)

    fun add(band: Int, glyph: Int, centerY: Float) {
        val count = counts[band]
        if (count == glyphs[band].size) return

        glyphs[band][count] = glyph
        centers[band][count] = centerY
        counts[band] = count + 1
    }

    fun countAt(band: Int) = counts[band]

    fun glyphsAt(band: Int) = glyphs[band]

    fun centersAt(band: Int) = centers[band]
}

private fun alphaBandOf(alpha: Float) = (alpha * ALPHA_BANDS).toInt().coerceIn(0, ALPHA_BANDS - 1)

private fun bandAlpha(band: Int) = (((band + 0.5f) / ALPHA_BANDS) * 255f).toInt()

/** The glyph alphabet rendered white into one bitmap, one square cell per character. */
private class GlyphAtlas(glyphPx: Float) {
    val cell = ceil(glyphPx * 1.35f).toInt().coerceAtLeast(1)
    val bitmap = createBitmap(cell * ATLAS_CHARS.size, cell)

    init {
        val canvas = android.graphics.Canvas(bitmap)
        val paint = android.graphics.Paint().apply {
            typeface = Typeface.MONOSPACE
            textSize = glyphPx
            textAlign = android.graphics.Paint.Align.CENTER
            color = android.graphics.Color.WHITE
            isAntiAlias = true
        }

        val baseline = cell / 2f - (paint.descent() + paint.ascent()) / 2f
        ATLAS_CHARS.forEachIndexed { index, char ->
            canvas.drawText(char.toString(), index * cell + cell / 2f, baseline, paint)
        }
    }

    fun selectGlyph(index: Int, into: Rect) = into.set(index * cell, 0, (index + 1) * cell, cell)
}

/** Per-column tints of the brand gradient, one filter for a trailing glyph and one for a head. */
private class ColumnTints(columnCount: Int, isDarkTheme: Boolean) {
    private val trail = arrayOfNulls<PorterDuffColorFilter>(columnCount)
    private val head = arrayOfNulls<PorterDuffColorFilter>(columnCount)

    init {
        for (index in 0 until columnCount) {
            val position = if (columnCount == 1) 0f else index.toFloat() / (columnCount - 1)
            val brand = BRAND_START.blendTowards(BRAND_END, position)
            val trailColor = if (isDarkTheme) brand else brand.blendTowards(Color.Black, 0.3f)

            trail[index] = tint(trailColor)
            head[index] = tint(
                trailColor.blendTowards(if (isDarkTheme) Color.White else Color.Black, 0.55f)
            )
        }
    }

    fun filterFor(columnIndex: Int, head: Boolean) =
        if (head) this.head[columnIndex] else trail[columnIndex]

    private fun tint(color: Color) = PorterDuffColorFilter(color.toArgb(), PorterDuff.Mode.SRC_IN)
}

private fun Color.blendTowards(target: Color, fraction: Float) = Color(
    red = red + (target.red - red) * fraction,
    green = green + (target.green - green) * fraction,
    blue = blue + (target.blue - blue) * fraction,
    alpha = alpha
)
