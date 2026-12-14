package dev.gio.androidfakerxposed.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush

/** Stands in for the blur behind a top bar: the page's colour, fading out where the bar ends. */
@Composable internal fun Modifier.topBarFade(): Modifier {
    val page = MaterialTheme.colorScheme.background
    val fade = Brush.verticalGradient(0f to page, .82f to page, 1f to page.copy(alpha = 0f))
    return drawBehind { drawRect(fade) }
}
