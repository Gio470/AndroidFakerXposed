package dev.gio.androidfakerxposed

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.gio.androidfakerxposed.core.Fields
import dev.gio.androidfakerxposed.core.RestartActions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Runs Fast Reboot in a ViewModel so it survives screen rotation. */
class RestartController(application: Application) : AndroidViewModel(application) {
    var busy by mutableStateOf(false)
        private set
    var result by mutableStateOf<RestartActions.Result?>(null)
        private set

    /** Whether the current result is already in the log, so a rotation does not log it twice. */
    var resultLogged = false

    fun clearResult() {
        if (!busy) result = null
    }

    fun start(selected: Set<String>) {
        if (busy) return
        busy = true
        result = null
        resultLogged = false
        viewModelScope.launch {
            try {
                val outcome = withContext(Dispatchers.IO) { closeEligible(selected) }
                // Nothing to close is not worth a dialog; Home already sends you to the Apps tab for that.
                result = outcome.takeIf { it.status != RestartActions.Status.NO_APPS }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                result = RestartActions.Result(RestartActions.Status.FAILED, 0, selected.size)
            } finally {
                busy = false
            }
        }
    }

    /** Only installed, same-user, non-system packages are passed to su. */
    private fun closeEligible(selected: Set<String>): RestartActions.Result {
        val context = getApplication<Application>()
        val self = context.applicationInfo.uid
        val user = self / 100000
        val eligible = selected.filter { pkg ->
            Fields.validPackage(pkg) && runCatching {
                val uid = context.packageManager.getApplicationInfo(pkg, 0).uid
                uid / 100000 == user && uid % 100000 >= 10000 && uid != self
            }.getOrDefault(false)
        }
        return RestartActions.closeApps(eligible, user, RestartActions.ProcessRunner())
    }
}
