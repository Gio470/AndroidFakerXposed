package dev.gio.androidfakerxposed

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.gio.androidfakerxposed.ui.*

private fun glyphForLog(kind: String) = when (kind) {
    "app" -> Glyphs.APPS
    "ids" -> Glyphs.ID_CARD
    "reboot" -> Glyphs.REBOOT
    else -> Glyphs.SHIELD
}

@Composable
internal fun LogsTab(m: AppModel, padding: PaddingValues) {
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

    Page(padding) {
        item { PageTitle("Logs") }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    ChipRow {
                        Chip(Glyphs.LOGS, count(entries.size, "entry", "entries"))
                    }
                }
                if (entries.isNotEmpty()) {
                    FakerButton("Clear", { clearing = true }, kind = ButtonKind.TEXT, glyph = Glyphs.TRASH)
                }
            }
        }
        if (entries.isEmpty()) {
            item {
                SettingRow(
                    "Nothing logged yet",
                    rowShape(0, 1),
                    Modifier.padding(top = 12.dp),
                    glyph = Glyphs.LOGS,
                    supporting = "Changes you make, Fast Reboot results and LSPosed problems show up here.",
                )
            }
        }
        for ((day, list) in days) {
            item(key = "day-$day") { SettingsHeader(day) }
            itemsIndexed(list, key = { i, _ -> "$day-$i" }) { i, entry ->
                SettingRow(
                    entry.text,
                    rowShape(i, list.size),
                    supporting = time.format(entry.time),
                    glyph = glyphForLog(entry.kind),
                    titleLines = 3,
                )
            }
        }
    }

    if (clearing) {
        Drawer(
            { clearing = false },
            "Clear the log?",
            "This removes ${count(entries.size, "entry", "entries")}. Your apps and their fake IDs are not affected.",
            actions = {
                FakerButton(
                    "Clear",
                    {
                        m.clearLog()
                        clearing = false
                    },
                    Modifier.weight(1f),
                    kind = ButtonKind.DANGER,
                    glyph = Glyphs.TRASH,
                    medium = true,
                )
            },
        )
    }
}
