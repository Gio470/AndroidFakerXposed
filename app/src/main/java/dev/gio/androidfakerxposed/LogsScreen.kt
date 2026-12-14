package dev.gio.androidfakerxposed

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.gio.androidfakerxposed.ui.*
import dev.gio.fina.ui.component.coui.ManagerTopBarButton

private fun iconFor(kind: String) = when (kind) {
    "app" -> Icons.Outlined.GridView
    "ids" -> Icons.Outlined.Fingerprint
    "reboot" -> Icons.Outlined.RestartAlt
    else -> Icons.Outlined.Shield
}

@Composable
internal fun LogsPage(m: AppModel) {
    val context = LocalContext.current
    var clearing by remember { mutableStateOf(false) }
    val entries = m.history
    val time = DateFormat.getTimeFormat(context)
    val days = entries.groupBy { entry ->
        when {
            DateUtils.isToday(entry.time) -> "Today"
            DateUtils.isToday(entry.time + DateUtils.DAY_IN_MILLIS) -> "Yesterday"
            else -> DateFormat.getMediumDateFormat(context).format(entry.time)
        }
    }

    FakerPage(
        "Logs",
        spacing = 0.dp,
        actions = {
            if (entries.isNotEmpty()) {
                ManagerTopBarButton({ clearing = true }) { Icon(Icons.Outlined.DeleteOutline, "Clear the log") }
            }
        },
    ) {
        if (entries.isEmpty()) item("empty") { FakerEmptyMessage("No log yet", Icons.AutoMirrored.Outlined.Article) }
        for ((day, list) in days) {
            item("day-$day") { FakerGroupTitle(day) }
            itemsIndexed(list, key = { i, _ -> "$day-$i" }, contentType = { _, _ -> "entry" }) { i, entry ->
                FakerRow(
                    i,
                    list.size,
                    entry.text,
                    time.format(entry.time),
                    leading = { Icon(iconFor(entry.kind), null) },
                )
            }
        }
    }

    if (clearing) {
        FakerDialog(
            { clearing = false },
            "Clear the log?",
            confirmAction("Clear", destructive = true) {
                m.clearLog()
                clearing = false
            },
            dismissAction("Cancel") { clearing = false },
        ) {
            Text("This removes ${count(entries.size, "entry", "entries")}. Your apps and their fake IDs are not affected.")
        }
    }
}
