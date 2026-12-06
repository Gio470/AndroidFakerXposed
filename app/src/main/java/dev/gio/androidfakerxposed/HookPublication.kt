package dev.gio.androidfakerxposed

import android.annotation.SuppressLint
import android.content.Context
import dev.gio.androidfakerxposed.core.HookSnapshot
import org.json.JSONObject

internal data class Publication(val saved: Boolean, val revision: Long, val detail: String)

internal object HookPublication {
    /** The snapshot hooked apps read: only apps that are on, and only their enabled fields. */
    fun encode(state: AppState): String {
        val active = state.identities.filterKeys { it in state.active }
        val profiles = JSONObject()
        for (identity in active.values) {
            profiles.put(identity.id, JSONObject(identity.values.filterKeys { it in identity.enabled }))
        }
        val text = JSONObject()
            .put("format", "androidfakerxposed.hooks")
            .put("schema", HookSnapshot.SCHEMA)
            .put("revision", state.revision)
            .put("enabled", true)
            .put("apps", JSONObject(active.mapValues { it.value.id }))
            .put("profiles", profiles)
            .toString()
        HookSnapshot.parse(text)
        return text
    }

    // LSPosed (API 93+) redirects this world-readable file so scoped apps can read it with XSharedPreferences.
    @Suppress("DEPRECATION")
    @SuppressLint("WorldReadableFiles")
    fun publish(context: Context, state: AppState): Publication = try {
        val text = encode(state)
        val prefs = context.getSharedPreferences(HookSnapshot.FILE, Context.MODE_WORLD_READABLE)
        check(prefs.edit().clear().putString(HookSnapshot.KEY, text).putLong("revision", state.revision).commit())
        Publication(true, state.revision, "Saved. Close and reopen your selected apps to apply changes.")
    } catch (_: SecurityException) {
        Publication(false, -1, "Saved on this phone only. Enable AndroidFakerXposed in LSPosed, then reopen it.")
    } catch (error: Exception) {
        Publication(
            false,
            -1,
            "Saved on this phone only. Shared settings could not be written (${error.javaClass.simpleName}).",
        )
    }
}
