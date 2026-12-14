package dev.gio.androidfakerxposed.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.itos.coui.menu.rememberCouiWindowBackdrop
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.dialog.CouiDialogAction
import com.itos.coui.dialog.CouiDialogDefaults
import com.itos.coui.dialog.Dialog
import com.itos.coui.theme.CouiTheme
import dev.gio.fina.ui.util.contrastRatio

/** The button that does what a dialog asks about. */
@Composable
internal fun confirmAction(text: String, enabled: Boolean = true, destructive: Boolean = false, onClick: () -> Unit): CouiDialogAction {
    val error = MaterialTheme.colorScheme.error
    val view = LocalView.current
    val click = { Feedback.tap(view); onClick() }
    if (!destructive) {
        val colors = CouiButtonDefaults.primaryColors()
        // COUI writes in white, which can't be read on the light accent of some custom colours.
        val readable = contrastRatio(colors.surface, colors.content) >= 3f
        val shown = if (readable) colors else colors.copy(content = CouiTheme.colorScheme.onAccent)
        return CouiDialogAction(text, click, enabled, CouiButtonStyle.Primary, shown)
    }
    return CouiDialogAction(text, click, enabled, CouiButtonStyle.Secondary, CouiButtonDefaults.secondaryColors().copy(content = error))
}

/** The button that only closes a dialog. */
@Composable
internal fun dismissAction(text: String, onClick: () -> Unit): CouiDialogAction {
    val view = LocalView.current
    return CouiDialogAction(text, { Feedback.tap(view); onClick() })
}

/** FinaSU's dialog. It scrolls by itself, so [content] needs its own limit only for a list inside it. */
@Composable
internal fun FakerDialog(
    onDismissRequest: () -> Unit,
    title: String,
    confirm: CouiDialogAction,
    dismiss: CouiDialogAction,
    content: @Composable ColumnScope.() -> Unit,
) {
    val backdrop = rememberCouiWindowBackdrop()
    val glass = backdrop != null && CouiDialogDefaults.isMaterialSupported()
    val colors = CouiDialogDefaults.themeColors(CouiTheme.isDark)
    Dialog(
        visible = true, onDismissRequest = onDismissRequest, title = title, confirmAction = confirm, dismissAction = dismiss, dark = CouiTheme.isDark,
        backdrop = backdrop, material = if (glass) CouiDialogDefaults.material(CouiTheme.isDark) else null,
        // Without the glass, a dark dialog has the page's colour and gets lost on it.
        colors = if (glass) colors else colors.copy(surface = fakerColors.card.compositeOver(colors.surface)),
    ) {
        FakerText {
            CompositionLocalProvider(LocalContentColor provides fakerColors.text, LocalOnCard provides true) {
                ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                    Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
                }
            }
        }
    }
}
