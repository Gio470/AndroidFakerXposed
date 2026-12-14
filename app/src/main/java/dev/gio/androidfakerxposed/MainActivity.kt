package dev.gio.androidfakerxposed

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.unit.Density
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import dev.gio.androidfakerxposed.core.Fields
import dev.gio.androidfakerxposed.core.RestartActions
import dev.gio.androidfakerxposed.ui.Feedback
import dev.gio.androidfakerxposed.ui.SoundConfig
import dev.gio.androidfakerxposed.ui.UiSounds
import dev.gio.fina.ui.theme.FontConfig
import dev.gio.fina.ui.theme.LookConfig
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
            val undo = snackbar.showSnackbar("New IDs set", "Undo") == SnackbarResult.ActionPerformed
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

    /** A problem to report, with the error sound and buzz. */
    fun notice(text: String) {
        Feedback.error(activity.window?.decorView)
        activity.lifecycleScope.launch { snackbar.showSnackbar(text) }
    }
}

class MainActivity : ComponentActivity() {
    private lateinit var model: AppModel

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        var contentReady = false
        val started = SystemClock.uptimeMillis()
        splash.setKeepOnScreenCondition { !contentReady || SystemClock.uptimeMillis() - started < SPLASH_MILLIS }

        FontConfig.load()
        UiSounds.init(this)
        model = AppModel(this, ViewModelProvider(this)[RestartController::class.java])
        model.loadApps()

        setContent {
            val dark = LookConfig.isDark
            DisposableEffect(dark) {
                val clear = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(clear, clear)
                if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
                onDispose { }
            }
            val view = LocalView.current
            SideEffect { view.isHapticFeedbackEnabled = SoundConfig.haptics }
            val density = LocalDensity.current
            val scale = LookConfig.pageScale
            CompositionLocalProvider(
                LocalUriHandler provides safeUriHandler(),
                LocalDensity provides remember(density, scale) { Density(density.density * scale, density.fontScale) },
            ) {
                FakerApp(model)
                SideEffect { contentReady = true }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        model.publish()
    }

    private companion object {
        const val SPLASH_MILLIS = 500L
    }
}

/** Opens links, and says so when nothing on the phone can. */
@Composable
private fun safeUriHandler(): UriHandler {
    val context = LocalContext.current
    val system = LocalUriHandler.current
    return remember(context, system) {
        object : UriHandler {
            override fun openUri(uri: String) {
                try {
                    system.openUri(uri)
                } catch (_: IllegalArgumentException) {
                    Toast.makeText(context, R.string.external_link_open_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
