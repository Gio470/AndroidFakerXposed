/*
 * Copyright 2026 Morphe.
 * https://github.com/MorpheApp/morphe-manager
 */

package dev.gio.androidfakerxposed.ui.backgrounds

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds

enum class BackgroundType(val displayName: String) {
    CIRCLES("Circles"),
    RINGS("Rings"),
    MESH("Mesh"),
    SPACE("Space"),
    SHAPES("Shapes"),
    SNOW("Snow"),
    GRID("Grid"),
    PARTICLES("Particles"),
    MATRIX("Matrix"),
    NONE("None"),
    RANDOM("Random");

    companion object {
        val RANDOMIZABLE: List<BackgroundType> = entries.filter { it != NONE && it != RANDOM }
    }
}

/** Draws [type], or [resolvedType] when [type] is [BackgroundType.RANDOM]. */
@Composable
fun AnimatedBackground(
    type: BackgroundType = BackgroundType.CIRCLES,
    resolvedType: BackgroundType? = null,
    enableParallax: Boolean = true
) {
    val effectiveType = if (type == BackgroundType.RANDOM) resolvedType ?: BackgroundType.CIRCLES else type
    val modifier = Modifier.fillMaxSize()

    Box(Modifier.fillMaxSize().clipToBounds()) {
        when (effectiveType) {
            BackgroundType.CIRCLES -> CirclesBackground(modifier, enableParallax)
            BackgroundType.RINGS -> RingsBackground(modifier, enableParallax)
            BackgroundType.MESH -> MeshBackground(modifier, enableParallax)
            BackgroundType.SPACE -> SpaceBackground(modifier, enableParallax)
            BackgroundType.SHAPES -> ShapesBackground(modifier, enableParallax)
            BackgroundType.SNOW -> SnowBackground(modifier, enableParallax)
            BackgroundType.GRID -> GridBackground(modifier, enableParallax)
            BackgroundType.PARTICLES -> ParticlesBackground(modifier, enableParallax)
            BackgroundType.MATRIX -> MatrixBackground(modifier, enableParallax)
            BackgroundType.NONE, BackgroundType.RANDOM -> Unit
        }
    }
}
