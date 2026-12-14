package dev.gio.fina.ui.component.material

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.RippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import dev.gio.androidfakerxposed.ui.Feedback

private val TransparentRipple = RippleConfiguration(color = Color.Transparent)

/** An icon button that shrinks while pressed instead of showing a ripple. */
@Composable
fun FolkIconButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    CompositionLocalProvider(LocalRippleConfiguration provides TransparentRipple) {
        IconButton(
            onClick = {
                Feedback.tap(view)
                onClick()
            },
            modifier = Modifier.folkPressScale(interactionSource),
            interactionSource = interactionSource,
            content = content,
        )
    }
}
