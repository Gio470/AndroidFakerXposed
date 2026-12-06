package dev.gio.androidfakerxposed

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import dev.gio.androidfakerxposed.ui.*

@Composable
internal fun HomeTab(m: AppModel, padding: PaddingValues, openApps: () -> Unit, reboot: () -> Unit) {
    var randomizing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (m.checkedAt == null) m.checkStatus() }
    val on = m.state.active.size
    val closable = m.closableApps.size
    val rebootStatus = when {
        closable == 0 -> "Turn on an app first"
        !m.published -> "Saving for LSPosed"
        else -> "Close apps so they reload their IDs"
    }

    Page(padding) {
        item { PageTitle("AndroidFakerXposed") }
        item {
            ChipRow {
                Chip(Glyphs.SHIELD, "${listOf(m.rootOk, m.lsposedOk, m.scopeOk).count { it == true }} of 3 verified")
                Chip(Glyphs.CHECK, "${count(on, "app")} on")
            }
        }
        item { GroupLabel("System status") }
        item { SystemStatusCard(m) }
        item { GroupLabel("Actions") }
        item {
            CardGrid(
                listOf(
                    CardItem(
                        Glyphs.REBOOT,
                        "Fast Reboot",
                        rebootStatus,
                        onClick = {
                            when {
                                closable == 0 -> openApps()
                                m.published -> reboot()
                                else -> m.notice("Waiting for LSPosed to save your settings")
                            }
                        },
                    ),
                    CardItem(
                        Glyphs.SHUFFLE,
                        "Randomize IDs",
                        if (on == 0) "Turn on an app first" else "New IDs for ${count(on, "app")}",
                        onClick = { if (on == 0) openApps() else randomizing = true },
                    ),
                )
            )
        }
    }

    if (randomizing) {
        Drawer(
            { randomizing = false },
            "Randomize IDs?",
            "${count(on, "app")} get new random IDs. Device and carrier details stay the same. " +
                "You can undo this right after.",
            actions = {
                FakerButton(
                    "Randomize",
                    {
                        randomizing = false
                        m.randomizeAll()
                    },
                    Modifier.weight(1f),
                    glyph = Glyphs.SHUFFLE,
                    medium = true,
                )
            },
        )
    }
}
