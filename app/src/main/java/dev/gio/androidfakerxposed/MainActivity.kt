package dev.gio.androidfakerxposed

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import dev.gio.androidfakerxposed.core.Fields
import dev.gio.androidfakerxposed.core.RestartActions
import dev.gio.androidfakerxposed.ui.FakerTheme
import dev.gio.androidfakerxposed.ui.Feedback
import dev.gio.androidfakerxposed.ui.Palette
import dev.gio.androidfakerxposed.ui.StartupSplash
import dev.gio.androidfakerxposed.ui.UiSettings
import dev.gio.androidfakerxposed.ui.UiSounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class AppModel(val activity: MainActivity, val restart: RestartController) {
    private val store = Store(activity)
    var state by mutableStateOf(store.read())
        private set
    var apps by mutableStateOf<List<InstalledApp>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var ui by mutableStateOf(store.readUi())
        private set
    var history by mutableStateOf(store.readLog())
        private set
    val snackbar = SnackbarHostState()
    val icons = android.util.LruCache<String, ImageBitmap>(64)

    var publication by mutableStateOf(Publication(false, -1, "Preparing shared settings…"))
        private set
    val published get() = publication.saved && publication.revision == state.revision
    private var publicationRequest = 0
    private var lastPublished: Boolean? = null

    fun label(pkg: String) = apps.firstOrNull { it.pkg == pkg }?.label ?: pkg
    fun identity(pkg: String) = state.identities[pkg]

    private fun change(next: AppState): Boolean {
        state = runCatching { store.save(next) }.getOrElse {
            notice(it.message ?: "Could not save")
            return false
        }
        publish()
        return true
    }

    private fun update(pkg: String, next: Identity) = change(state.copy(identities = state.identities + (pkg to next)))

    /** Turns AndroidFakerXposed on or off for an app. Its identity is created on first use and kept while off. */
    fun setEnabled(pkg: String, on: Boolean) {
        val isNew = pkg !in state.identities
        if (on && isNew && state.identities.size >= AppState.MAX_APPS) {
            notice("AndroidFakerXposed can manage up to ${AppState.MAX_APPS} apps")
            return
        }
        val identities = if (on && isNew) state.identities + (pkg to newIdentity()) else state.identities
        val active = if (on) state.active + pkg else state.active - pkg
        if (change(state.copy(identities = identities, active = active))) {
            log("app", "${if (on) "Turned on" else "Turned off"} ${label(pkg)}")
        }
    }

    fun toggleField(pkg: String, key: String, on: Boolean) {
        val identity = identity(pkg) ?: return
        val enabled = if (on) identity.enabled + key else identity.enabled - key
        if (update(pkg, identity.copy(enabled = enabled))) {
            log("ids", "${if (on) "Turned on" else "Turned off"} ${Fields.get(key).title} for ${label(pkg)}")
        }
    }

    fun setValue(pkg: String, key: String, value: String): Boolean {
        val identity = identity(pkg) ?: return false
        if (!update(pkg, identity.copy(values = identity.values + (key to value)))) return false
        log("ids", "Changed ${Fields.get(key).title} for ${label(pkg)}")
        return true
    }

    fun applyPreset(pkg: String, values: Map<String, String>, enable: Set<String>, name: String) {
        val identity = identity(pkg) ?: return
        if (update(pkg, identity.copy(values = identity.values + values, enabled = identity.enabled + enable))) {
            log("ids", "Applied $name to ${label(pkg)}")
        }
    }

    /** New random IDs for every app that is on, with Undo. */
    fun randomizeAll() {
        val previous = state
        val apps = state.active.filter { it in state.identities }
        val randomized = apps.associateWith { state.identities.getValue(it).randomized() }
        if (apps.isEmpty() || !change(state.copy(identities = state.identities + randomized))) return
        log("ids", "Regenerated IDs for ${apps.size} ${if (apps.size == 1) "app" else "apps"}")
        Feedback.success(activity.window?.decorView)
        val revision = state.revision
        activity.lifecycleScope.launch {
            val undo = snackbar.showSnackbar("Identifiers regenerated", "Undo", withDismissAction = true) ==
                SnackbarResult.ActionPerformed
            if (undo && state.revision == revision && change(previous)) log("ids", "Undid regenerating IDs")
        }
    }

    // Home's status checks: root via su; LSPosed via the self-hook, accepted shared settings or its database;
    // scope from LSPosed's database.
    var root by mutableStateOf<RestartActions.Root?>(null)
        private set
    var hooked by mutableStateOf(ModuleStatus.isActive())
        private set
    var scope by mutableStateOf<ScopeResult?>(null)
        private set
    var checkedAt by mutableStateOf<Long?>(null)
        private set
    var checking by mutableStateOf(false)
        private set
    val lsposed get() = hooked || publication.saved || (scope as? ScopeResult.Read)?.moduleEnabled == true

    val rootOk: Boolean? get() = root?.let { it == RestartActions.Root.GRANTED }
    val lsposedOk: Boolean? get() = if (checkedAt == null || checking) null else lsposed
    val scopeOk: Boolean? get() = if (scope == null) null else outOfScope?.isEmpty() == true

    /** Apps that are on but not in the module's LSPosed scope, or null when the scope could not be read. */
    val outOfScope: List<String>?
        get() {
            val read = scope as? ScopeResult.Read ?: return null
            return closableApps.filter { it !in read.apps }.sortedBy { label(it).lowercase() }
        }

    /** Apps that are on and still installed, so Fast Reboot has something to close. */
    val closableApps: Set<String>
        get() {
            if (apps.isEmpty()) return state.active
            val installed = apps.mapTo(HashSet()) { it.pkg }
            return state.active.filterTo(mutableSetOf()) { it in installed }
        }

    fun checkStatus() {
        if (checking) return
        checking = true
        root = null
        scope = null
        publish()
        activity.lifecycleScope.launch {
            root = withContext(Dispatchers.IO) { RestartActions.checkRoot(RestartActions.ProcessRunner()) }
            scope = if (root != RestartActions.Root.GRANTED) {
                ScopeResult.NoRoot
            } else {
                withContext(Dispatchers.IO) {
                    val user = activity.applicationInfo.uid / 100000
                    LsposedScope.read(LsposedScope.suReader, activity.cacheDir, activity.packageName, user)
                }
            }
            hooked = ModuleStatus.isActive()
            checkedAt = System.currentTimeMillis()
            checking = false
        }
    }

    /** [previewSound] plays the sound style once it is ready, so a choice can be heard. */
    fun updateUi(next: UiSettings, previewSound: Boolean = false) {
        ui = next
        Feedback.apply(next, previewSound)
        runCatching { store.writeUi(next) }
    }

    fun log(kind: String, text: String) {
        history = (listOf(LogEntry(System.currentTimeMillis(), kind, text)) + history).take(LogCodec.LIMIT)
        runCatching { store.writeLog(history) }
    }

    fun clearLog() {
        history = emptyList()
        runCatching { store.writeLog(history) }
    }

    fun loadApps() {
        if (loading) return
        loading = true
        activity.lifecycleScope.launch {
            runCatching { withContext(Dispatchers.IO) { installedApps(activity) } }
                .onSuccess { apps = it }
                .onFailure { notice("Could not load installed apps") }
            loading = false
        }
    }

    /** Writes the snapshot hooked apps read. Logs only when publishing starts failing or recovers. */
    fun publish() {
        val request = ++publicationRequest
        activity.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { store.publish() }
            val stale = request != publicationRequest ||
                (result.revision >= 0 && result.revision != state.revision)
            if (stale) return@launch
            publication = result
            if (!result.saved && lastPublished != false) log("lsposed", result.detail)
            if (result.saved && lastPublished == false) log("lsposed", "Settings saved for LSPosed again")
            lastPublished = result.saved
        }
    }

    /** A problem to report: a toast with the error sound and buzz. */
    fun notice(text: String) = Feedback.toast(activity, activity.window?.decorView, text, success = false)
}

class MainActivity : ComponentActivity() {
    private lateinit var model: AppModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        model = AppModel(this, ViewModelProvider(this)[RestartController::class.java])
        UiSounds.init(this, model.ui)
        Feedback.apply(model.ui)
        model.loadApps()
        setContent { AppTheme(model) { FakerApp(model) } }
        if (savedInstanceState == null) {
            val systemDark =
                resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            StartupSplash.show(this, model.ui, schemeFor(model.ui, isDark(model.ui, systemDark)))
        }
    }

    override fun onResume() {
        super.onResume()
        model.publish()
    }

    private fun schemeFor(ui: UiSettings, dark: Boolean) =
        Palette.scheme(Palette.seed(this, ui), dark, Palette.style(ui), ui.pureBlack)
}

private fun isDark(ui: UiSettings, systemDark: Boolean) = ui.theme == "dark" || ui.theme == "system" && systemDark

/** The generated palette, light or dark per the Theme setting, with matching system bar icons. */
@Composable
private fun AppTheme(m: AppModel, content: @Composable () -> Unit) {
    val ui = m.ui
    val dark = isDark(ui, isSystemInDarkTheme())
    val scheme = remember(ui.dynamic, ui.customColor, ui.paletteStyle, ui.pureBlack, dark) {
        Palette.scheme(Palette.seed(m.activity, ui), dark, Palette.style(ui), ui.pureBlack)
    }
    val view = LocalView.current
    SideEffect {
        WindowCompat.getInsetsController(m.activity.window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    FakerTheme(scheme, ui, content)
}
