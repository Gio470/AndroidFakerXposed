package dev.gio.fina.ui.component.coui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.itos.coui.menu.ProvideCouiMenuBackdrop
import dev.gio.fina.ui.component.bottombar.isRealTimeBlurAvailable

private val CouiMenuWindowVerticalMargin = 96.dp

/** Gives menus and dialogs the page to blur. Where Android can't, they get none and stay solid instead of see-through. */
@Composable
internal fun ProvideMenuBackdrop(content: @Composable (Modifier) -> Unit) {
    if (isRealTimeBlurAvailable()) ProvideCouiMenuBackdrop(content = content) else content(Modifier)
}

/** A menu taller than the window is centred on it and overflows above the screen. */
@Composable
internal fun rememberCouiMenuHeightModifier(): Modifier {
    val windowHeight = LocalWindowInfo.current.containerSize.height
    val density = LocalDensity.current
    return remember(windowHeight, density) {
        if (windowHeight <= 0) {
            Modifier
        } else {
            Modifier.heightIn(
                max = with(density) {
                    (windowHeight - CouiMenuWindowVerticalMargin.roundToPx())
                        .coerceAtLeast(0)
                        .toDp()
                },
            )
        }
    }
}
