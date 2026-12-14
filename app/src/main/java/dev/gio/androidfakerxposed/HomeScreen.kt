package dev.gio.androidfakerxposed

import android.text.format.DateFormat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import dev.gio.androidfakerxposed.core.RestartActions.Root
import dev.gio.androidfakerxposed.ui.*
import dev.gio.fina.ui.screen.home.HomeFact
import dev.gio.fina.ui.screen.home.HomePagerCoui
import dev.gio.fina.ui.screen.home.HomeState
import dev.gio.fina.ui.screen.home.HomeStatus

/** Whether the module works, and what can be done for all apps at once. */
@Composable
internal fun HomePage(m: AppModel, openApps: () -> Unit, reboot: () -> Unit) {
    var randomizing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (m.checkedAt == null) m.checkStatus() }
    val on = m.state.active.size
    val closable = m.closableApps.size

    HomePagerCoui(homeState(m), m::checkStatus, LocalBottomSpace.current) {
        FakerActions(
            listOf(
                FakerAction(
                    Icons.Outlined.RestartAlt,
                    "Fast Reboot",
                    when {
                        closable == 0 -> "Turn on an app first"
                        !m.published -> "Saving for LSPosed"
                        else -> "Close apps so they reload their IDs"
                    },
                    enabled = !m.restart.busy,
                ) {
                    when {
                        closable == 0 -> openApps()
                        m.published -> reboot()
                        else -> m.notice("Waiting for LSPosed to save your settings")
                    }
                },
                FakerAction(
                    Icons.Outlined.Shuffle,
                    "Randomize IDs",
                    if (on == 0) "Turn on an app first" else "New IDs for ${count(on, "app")}",
                ) { if (on == 0) openApps() else randomizing = true },
            ),
        )
    }

    if (randomizing) {
        FakerDialog(
            { randomizing = false },
            "Randomize IDs?",
            confirmAction("Randomize") {
                randomizing = false
                m.randomizeAll()
            },
            dismissAction("Cancel") { randomizing = false },
        ) { Text("New random IDs for ${count(on, "app")}. Device and carrier details stay the same.") }
    }
}

@Composable
private fun homeState(m: AppModel): HomeState {
    val checks = listOf(m.rootOk, m.lsposedOk, m.scopeOk)
    val passed = checks.count { it == true }
    val status = when {
        null in checks -> HomeStatus.Checking
        passed == checks.size -> HomeStatus.Ready
        else -> HomeStatus.Attention
    }
    val on = m.state.active.size
    val missing = m.outOfScope.orEmpty()
    val time = DateFormat.getTimeFormat(LocalContext.current)
    return HomeState(
        status = status,
        title = when (status) {
            HomeStatus.Ready -> "Working"
            HomeStatus.Checking -> "Checking…"
            HomeStatus.Attention -> "Needs attention"
        },
        summary = when {
            status == HomeStatus.Checking -> "Root, LSPosed and app scope"
            status == HomeStatus.Ready -> if (on == 0) "No apps are on" else "${count(on, "app")} on"
            m.lsposedOk == false -> "Enable it in LSPosed, then reopen it"
            m.rootOk == false -> "Fast Reboot needs root"
            m.scope == ScopeResult.NotFound -> "LSPosed was not found"
            m.scope == ScopeResult.Unreadable -> "LSPosed's scope could not be read"
            else -> "Add ${names(m, missing)} to its scope in LSPosed"
        },
        passed = if (status == HomeStatus.Checking) "" else "$passed of ${checks.size}",
        facts = listOfNotNull(
            HomeFact(
                "Root access",
                when (m.root) {
                    null -> "Checking…"
                    Root.GRANTED -> "Granted"
                    Root.DENIED -> "Denied"
                    Root.MISSING -> "Not found"
                },
            ),
            HomeFact(
                "LSPosed",
                when {
                    m.lsposedOk == null -> "Checking…"
                    m.hooked -> "Active"
                    m.lsposed -> "Enabled"
                    else -> "Not enabled"
                },
            ),
            HomeFact(
                "App scope",
                when (m.scope) {
                    null -> "Checking…"
                    ScopeResult.NoRoot -> "Needs root"
                    ScopeResult.NotFound -> "Not found"
                    ScopeResult.Unreadable -> "Unreadable"
                    is ScopeResult.Read -> when {
                        m.closableApps.isEmpty() -> "No apps on"
                        missing.isEmpty() -> if (m.closableApps.size == 1) "1 app" else "All ${m.closableApps.size} apps"
                        else -> "${missing.size} missing"
                    }
                },
            ),
            m.checkedAt?.let { HomeFact("Last check", time.format(it)) },
        ),
    )
}

/** "ChatGPT", "ChatGPT and Maps", or "ChatGPT, Maps and 3 more". */
private fun names(m: AppModel, pkgs: List<String>): String {
    val labels = pkgs.map(m::label)
    return when {
        labels.size <= 1 -> labels.joinToString()
        labels.size <= 3 -> labels.dropLast(1).joinToString(", ") + " and " + labels.last()
        else -> labels.take(2).joinToString(", ") + " and ${labels.size - 2} more"
    }
}
