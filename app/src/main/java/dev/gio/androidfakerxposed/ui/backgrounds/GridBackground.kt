/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-manager
 */

package dev.gio.androidfakerxposed.ui.backgrounds

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

/** A grid of dots pulsing in concentric ripples from the screen center. */
@Composable
fun GridBackground(modifier: Modifier = Modifier, enableParallax: Boolean = true) {
    val primaryColor   = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor  = MaterialTheme.colorScheme.tertiary

    val parallaxState = rememberParallaxState(enableParallax, sensitivity = 0.15f)
    val time = rememberAnimatedTime()

    Canvas(modifier = modifier.fillMaxSize()) {
        val t     = time.value
        val tiltX = parallaxState.tiltX.value
        val tiltY = parallaxState.tiltY.value
        val twoPi = 2f * PI.toFloat()

        val cols  = 11
        val rows  = 20
        val cellW = size.width  / (cols - 1).toFloat()
        val cellH = size.height / (rows - 1).toFloat()
        val maxDist = sqrt(size.width * size.width + size.height * size.height) * 0.5f

        for (row in 0 until rows) {
            for (col in 0 until cols) {
                val baseX = col * cellW + tiltX * 12f
                val baseY = row * cellH + tiltY * 12f

                val dx = baseX - size.width  * 0.5f
                val dy = baseY - size.height * 0.5f
                val dist = sqrt(dx * dx + dy * dy)

                val wave = sin(t * twoPi / 3800f - dist * 0.012f)
                val radius = (5.0f + wave * 2.5f).coerceAtLeast(0.8f)

                val color = when ((col + row) % 3) {
                    0    -> primaryColor
                    1    -> secondaryColor
                    else -> tertiaryColor
                }

                val edgeDim = (1f - dist / maxDist).coerceIn(0.55f, 1f)
                val alpha = ((0.30f + wave * 0.10f) * edgeDim).coerceIn(0f, 0.50f)

                drawCircle(
                    color  = color.copy(alpha = alpha),
                    radius = radius,
                    center = Offset(baseX, baseY)
                )
            }
        }
    }
}
