package dev.gio.androidfakerxposed.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.layout.Divider as CouiDivider
import com.itos.coui.text.CouiTextKind
import dev.gio.fina.ui.component.coui.*

@Composable
internal fun FakerCard(modifier: Modifier = Modifier, color: Color = fakerColors.card, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), color = color, contentColor = fakerColors.text, shape = FakerShapes.card) {
        CompositionLocalProvider(LocalOnCard provides true) {
            ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
            }
        }
    }
}

/** A row of a long list. Neighbouring rows join into one card, so lists stay lazy. [mono] is for IDs. */
@Composable
internal fun FakerRow(
    index: Int,
    count: Int,
    title: String,
    summary: String,
    onClick: (() -> Unit)? = null,
    mono: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    leadingSize: Dp = CouiPageDefaults.iconSize,
    trailing: (@Composable () -> Unit)? = null,
) {
    SegmentedItem(index, count) {
        if (index > 0) {
            val icon = if (leading == null) 0.dp else leadingSize + CouiPageDefaults.iconSpacing
            CouiDivider(startIndent = CouiPageDefaults.rowPadding + icon)
        }
        // COUI leaves almost no room between a full line and what follows it.
        val end = if (trailing == null) Modifier else Modifier.padding(end = 8.dp)
        CouiListItem(
            onClick = onClick,
            headlineContent = { Text(title, end) },
            supportingContent = {
                Text(
                    summary,
                    end,
                    fontFamily = if (mono) FontFamily.Monospace else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingContent = leading,
            trailingContent = trailing,
        )
    }
}

internal class FakerAction(
    val icon: ImageVector,
    val title: String,
    val summary: String,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/** Things to do, one per row. */
@Composable
internal fun FakerActions(actions: List<FakerAction>) = SegmentedColumn(
    couiDividerStartIndent = CouiPageDefaults.rowPadding + CouiPageDefaults.iconSize + CouiPageDefaults.iconSpacing,
    content = actions.map { action ->
        {
            CouiListItem(
                onClick = action.onClick,
                enabled = action.enabled,
                headlineContent = { Text(action.title) },
                supportingContent = { Text(action.summary) },
                leadingContent = { Icon(action.icon, null) },
                trailingContent = { ManagerNextIcon() },
            )
        }
    },
)

@Composable
internal fun FakerEmptyMessage(title: String, icon: ImageVector = Icons.Rounded.SearchOff) =
    ManagerEmptyState(icon, title, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp))

/** A page with nothing on it yet, and what to do about it. */
@Composable
internal fun FakerStart(icon: ImageVector, title: String, description: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 56.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ManagerEmptyState(
            icon,
            title,
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
            description,
        )
        content()
    }
}

/** Names the rows below it. */
@Composable
internal fun FakerGroupTitle(title: String) = Text(
    title,
    Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp),
    style = rememberCouiTextStyle(CouiTextKind.GroupTitle),
    color = fakerColors.summary,
)
