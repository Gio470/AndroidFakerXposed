package dev.gio.androidfakerxposed.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.itos.coui.button.CouiButtonDefaults
import com.itos.coui.button.CouiButtonStyle
import com.itos.coui.switch.Switch
import dev.gio.fina.ui.component.coui.ManagerActionButton
import dev.gio.fina.ui.component.coui.switchColors

@Composable
private fun Labeled(content: @Composable RowScope.() -> Unit) = ProvideTextStyle(CouiButtonDefaults.textStyle()) {
    Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically, content = content)
}

@Composable
internal fun FakerButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    ManagerActionButton(onClick, modifier, style = CouiButtonStyle.Primary, colors = CouiButtonDefaults.primaryColors()) {
        Labeled(content)
    }

@Composable
internal fun FakerTonalButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    ManagerActionButton(onClick, modifier, colors = CouiButtonDefaults.secondaryColors()) { Labeled(content) }

/** A switch on a row that does something else when tapped. [label] is what it turns on, for screen readers. */
@Composable
internal fun FakerSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, label: String) {
    val view = LocalView.current
    Switch(
        modifier = Modifier.semantics { contentDescription = label },
        checked = checked,
        onCheckedChange = {
            onCheckedChange(it)
            Feedback.toggle(view, it)
        },
        colors = switchColors(checked),
    )
}
