package dev.gio.androidfakerxposed

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.*
import androidx.navigation3.scene.SceneInfo
import androidx.navigation3.scene.SinglePaneSceneStrategy
import androidx.navigation3.scene.rememberSceneState
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.itos.coui.layout.Scaffold
import dev.gio.androidfakerxposed.core.RestartActions
import dev.gio.androidfakerxposed.core.RestartActions.Status
import dev.gio.androidfakerxposed.ui.*
import dev.gio.fina.ui.MainScreen
import dev.gio.fina.ui.component.bottombar.BottomBarDestination
import dev.gio.fina.ui.component.bottombar.NavBarVisibilityConfig
import dev.gio.fina.ui.component.bottombar.NavigationBadgeState
import dev.gio.fina.ui.component.bottombar.coui.CouiFloatingBarReservedHeight
import dev.gio.fina.ui.component.coui.CouiSnackBarHost
import dev.gio.fina.ui.navigation3.*
import dev.gio.fina.ui.screen.about.AboutScreen
import dev.gio.fina.ui.screen.about.LicenseTextScreen
import dev.gio.fina.ui.screen.about.LicensesScreen
import dev.gio.fina.ui.screen.colorpalette.ColorPaletteScreen
import dev.gio.fina.ui.screen.settings.CategorySettingsScreen
import dev.gio.fina.ui.screen.settings.SettingPagerCoui
import dev.gio.fina.ui.theme.FinaTheme
import kotlinx.coroutines.flow.drop

internal fun count(n: Int, word: String, plural: String = word + "s") = "$n ${if (n == 1) word else plural}"

/** The window: the tabs, the pages opened from them, messages, and what opens on top. */
@Composable
internal fun FakerApp(m: AppModel) {
    val navigator = rememberNavigator(Route.Main)
    var tab by rememberSaveable { mutableStateOf(BottomBarDestination.Home) }
    var rebooting by rememberSaveable { mutableStateOf(false) }
    val view = LocalView.current
    LaunchedEffect(view) { snapshotFlow { tab }.drop(1).collect { Feedback.nav(view) } }

    fun openApps() {
        navigator.popUntil { it == Route.Main }
        if (NavBarVisibilityConfig.isVisible(BottomBarDestination.Apps)) tab = BottomBarDestination.Apps
        else navigator.push(Route.Tab(BottomBarDestination.Apps))
    }

    CompositionLocalProvider(LocalNavigator provides navigator) {
        FinaTheme {
            val page: @Composable (BottomBarDestination) -> Unit = { destination ->
                when (destination) {
                    BottomBarDestination.Home -> HomePage(m, ::openApps) { rebooting = true }
                    BottomBarDestination.Apps -> AppsPage(m) { navigator.push(Route.App(it)) }
                    BottomBarDestination.Logs -> LogsPage(m)
                    BottomBarDestination.Setting -> SettingPagerCoui(LocalBottomSpace.current)
                }
            }
            val entries = entryProvider<NavKey> {
                entry<Route.Main> {
                    MainScreen(tab, { tab = it }, NavigationBadgeState(m.state.active.size)) { destination, bottom ->
                        CompositionLocalProvider(LocalBottomSpace provides bottom) { page(destination) }
                    }
                }
                entry<Route.Tab> { key -> OpenedPage(navigator) { page(key.tab) } }
                entry<Route.App> { key -> OpenedPage(navigator) { AppPage(m, key.pkg) } }
                entry<Route.SettingsCategory> { key -> CategorySettingsScreen(key.key) }
                entry<Route.ColorPalette> { ColorPaletteScreen() }
                entry<Route.About> { AboutScreen() }
                entry<Route.Licenses> { LicensesScreen() }
                entry<Route.LicenseText> { key -> LicenseTextScreen(key.file) }
            }

            Box(Modifier.fillMaxSize()) {
                Scaffold(containerColor = MaterialTheme.colorScheme.background) { Pages(navigator, entries) }
                Messages(m, overBar = navigator.current() is Route.Main)
            }
            if (rebooting) FastRebootDialog(m) { rebooting = false }
            m.restart.result?.let { FastRebootResult(m, it, ::openApps) }
        }
    }
}

/** A page over the tabs: it has a back button, and no bar under it. */
@Composable
private fun OpenedPage(navigator: Navigator, content: @Composable () -> Unit) = CompositionLocalProvider(
    LocalPageBack provides navigator::pop,
    LocalBottomSpace provides WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
    content = content,
)

@Composable
private fun Pages(navigator: Navigator, entries: (NavKey) -> NavEntry<NavKey>) {
    val direction = LocalLayoutDirection.current
    val states = rememberSaveableStateHolderNavEntryDecorator<NavKey>()
    val decorated = rememberDecoratedNavEntries(
        backStack = navigator.backStack,
        entryDecorators = remember(states) { listOf(states) },
        entryProvider = entries,
    )
    val scene = rememberSceneState(
        entries = decorated,
        sceneStrategies = remember { listOf(SinglePaneSceneStrategy<NavKey>()) },
        onBack = navigator::pop,
    )
    val gesture = rememberNavigationEventState(
        currentInfo = SceneInfo(scene.currentScene),
        backInfo = scene.previousScenes.map { SceneInfo(it) },
    )
    NavigationBackHandler(
        state = gesture,
        isBackEnabled = scene.currentScene.previousEntries.isNotEmpty(),
        onBackCompleted = navigator::pop,
    )
    NavDisplay(
        sceneState = scene,
        navigationEventState = gesture,
        transitionSpec = { pushTransform(direction) },
        popTransitionSpec = { popTransform(direction) },
        predictivePopTransitionSpec = { popTransform(direction) },
    )
}

/** Notices, and what the app is busy with, over whichever page is open. */
@Composable
private fun BoxScope.Messages(m: AppModel, overBar: Boolean) {
    val busy = when {
        m.snackbar.currentSnackbarData != null -> null
        m.restart.busy -> "Closing your apps…"
        m.loading -> "Loading apps…"
        else -> null
    }
    Column(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .padding(bottom = if (overBar) CouiFloatingBarReservedHeight else 0.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        FakerBusy(busy)
        CouiSnackBarHost(m.snackbar)
    }
}

@Composable
private fun FastRebootDialog(m: AppModel, dismiss: () -> Unit) {
    val apps = m.closableApps
    FakerDialog(
        dismiss,
        "Fast Reboot",
        confirmAction("Close apps", enabled = m.published && apps.isNotEmpty()) {
            dismiss()
            m.restart.start(apps)
        },
        dismissAction("Cancel", onClick = dismiss),
    ) {
        Text(
            "Close the ${count(apps.size, "app")} AndroidFakerXposed is on for, so they load their fake IDs when reopened. " +
                "Save any work in them first. Root access is required.",
        )
    }
}

@Composable
private fun FastRebootResult(m: AppModel, result: RestartActions.Result, openApps: () -> Unit) {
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
    FakerDialog(
        m.restart::clearResult,
        if (result.status == Status.APPS_CLOSED) "Ready to reopen" else "Fast Reboot",
        confirmAction("Open apps") {
            m.restart.clearResult()
            openApps()
        },
        dismissAction("Done", onClick = m.restart::clearResult),
    ) { Text(message) }
}
