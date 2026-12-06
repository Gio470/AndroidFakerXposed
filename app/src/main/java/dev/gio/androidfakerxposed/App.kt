package dev.gio.androidfakerxposed

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.gio.androidfakerxposed.core.RestartActions.Status
import dev.gio.androidfakerxposed.ui.*

internal fun count(n: Int, word: String, plural: String = word + "s") = "$n ${if (n == 1) word else plural}"

private const val APPS_TAB = 1
private const val SETTINGS_TAB = 3
private const val APP_PAGE = "app:"
private const val SETTINGS_PAGE = "settings:"

/**
 * Home, Apps, Logs and Settings tabs. An app page or a Settings page opened over them turns the bar
 * into a back bar; scrolling a page folds the bar down to one bubble.
 */
@Composable
internal fun FakerApp(m: AppModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // The tab Settings was opened from, which back returns to.
    var lastTab by rememberSaveable { mutableIntStateOf(0) }
    // "app:<package>" or "settings:<category>".
    var openPage by rememberSaveable { mutableStateOf<String?>(null) }
    var reboot by rememberSaveable { mutableStateOf(false) }
    val view = LocalView.current
    val collapse = remember { BarCollapseState() }

    fun selectTab(next: Int) {
        if (next == tab) return
        Feedback.nav(view)
        if (next == SETTINGS_TAB) lastTab = tab
        tab = next
    }

    fun open(route: String) {
        Feedback.pageOpen()
        openPage = route
    }

    fun close() {
        Feedback.pageClose()
        openPage = null
    }

    BackHandler(openPage != null) { close() }
    BackHandler(openPage == null && tab == SETTINGS_TAB) { selectTab(lastTab) }
    val tabs = listOf(
        Tab("Home", Glyphs.HOME),
        Tab("Apps", Glyphs.APPS),
        Tab("Logs", Glyphs.LOGS),
        Tab("Settings", Glyphs.SETTINGS),
    )
    val motion = LocalUi.current.effectiveMotion
    val panels = remember { PanelHost() }
    val route = openPage ?: "tab:$tab"
    // Every page starts with the bar out.
    LaunchedEffect(route) { collapse.settle(collapsed = false) }
    val backTitle = when {
        openPage == null -> ""
        openPage!!.startsWith(APP_PAGE) -> m.label(openPage!!.removePrefix(APP_PAGE))
        else -> SettingsCategory.of(openPage!!.removePrefix(SETTINGS_PAGE))?.title.orEmpty()
    }

    CompositionLocalProvider(LocalPanelHost provides panels) {
        Box(Modifier.fillMaxSize()) {
            GlassScaffold(
                tabs,
                tab,
                ::selectTab,
                collapse,
                back = if (openPage != null) ::close else null,
                backTitle = backTitle,
                onBarExpand = { Feedback.tap(view) },
            ) { padding ->
                AnimatedContent(
                    route,
                    transitionSpec = {
                        if (motion == Motion.OFF) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else {
                            val slide = if (motion == Motion.Q_BOUNCY) {
                                spring(0.38f, 460f, IntOffset.VisibilityThreshold)
                            } else {
                                spring(0.82f, 380f, IntOffset.VisibilityThreshold)
                            }
                            (slideInHorizontally(slide) { it / 4 } + fadeIn(tween(180))) togetherWith fadeOut(tween(180))
                        }
                    },
                    label = "page",
                ) { shown ->
                    when {
                        shown == "tab:0" -> HomeTab(m, padding, openApps = { selectTab(APPS_TAB) }, reboot = { reboot = true })
                        shown == "tab:1" -> AppsTab(m, padding) { open(APP_PAGE + it) }
                        shown == "tab:2" -> LogsTab(m, padding)
                        shown == "tab:3" -> SettingsTab(m, padding) { open(SETTINGS_PAGE + it.name) }
                        shown.startsWith(SETTINGS_PAGE) ->
                            SettingsCategory.of(shown.removePrefix(SETTINGS_PAGE))?.let { SettingsPage(m, it, padding) }
                        else -> AppPage(m, shown.removePrefix(APP_PAGE), padding)
                    }
                }
            }
            SnackbarHost(
                m.snackbar,
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 88.dp),
            )
        }

        if (reboot) FastRebootDrawer(m) { reboot = false }
        if (m.restart.busy) {
            Drawer({}, "Applying your changes", dismissible = false) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                    Spacer(Modifier.width(18.dp))
                    Text("Closing your apps…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        m.restart.result?.let { result ->
            FastRebootResult(m, result) {
                m.restart.clearResult()
                openPage = null
                selectTab(APPS_TAB)
            }
        }
    }
}

@Composable
private fun FastRebootDrawer(m: AppModel, dismiss: () -> Unit) {
    val apps = m.closableApps
    Drawer(
        dismiss,
        "Fast Reboot",
        "Close the ${count(apps.size, "app")} AndroidFakerXposed is on for, so they load their fake IDs when reopened. " +
            "Save any work in them first. Root access is required.",
        actions = {
            FakerButton(
                "Close apps",
                {
                    dismiss()
                    m.restart.start(apps)
                },
                Modifier.weight(1f),
                glyph = Glyphs.REBOOT,
                enabled = m.published && apps.isNotEmpty(),
                medium = true,
            )
        },
    )
}

@Composable
private fun FastRebootResult(
    m: AppModel,
    result: dev.gio.androidfakerxposed.core.RestartActions.Result,
    openApps: () -> Unit,
) {
    val message = when (result.status) {
        Status.APPS_CLOSED -> "${count(result.completed, "app")} closed. Reopen an app to use its new IDs."
        Status.PARTIAL -> "${result.completed} of ${result.total} apps closed. Close the others from App info."
        Status.ROOT_UNAVAILABLE ->
            "Root access is unavailable. Check your root manager, or close the apps from App info."
        Status.ROOT_DENIED -> "Root access was not granted. Allow AndroidFakerXposed in your root manager and try again."
        Status.TIMED_OUT -> "The root request took too long. ${count(result.completed, "app")} closed."
        else -> "The apps could not be closed. Check root access, or close them from App info."
    }
    LaunchedEffect(result) {
        if (!m.restart.resultLogged) {
            m.log("reboot", "Fast Reboot: $message")
            m.restart.resultLogged = true
        }
    }
    Drawer(
        m.restart::clearResult,
        if (result.status == Status.APPS_CLOSED) "Ready to reopen" else "Fast Reboot",
        message,
        actions = {
            FakerButton("Done", m.restart::clearResult, Modifier.weight(1f), kind = ButtonKind.OUTLINED, medium = true)
            FakerButton("Open apps", openApps, Modifier.weight(1f), medium = true)
        },
    )
}

/** A tab's scrolling column, capped at 840dp wide on large screens. Scrolling it folds the bar. */
@Composable
internal fun Page(padding: PaddingValues, content: LazyListScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 840.dp).fillMaxSize().foldsBar(),
            contentPadding = padding,
            content = content,
        )
    }
}
