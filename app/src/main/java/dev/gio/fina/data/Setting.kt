package dev.gio.fina.data

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.gio.androidfakerxposed.PrivateSettings
import kotlin.reflect.KProperty
import org.json.JSONObject

/** The application, for code without a context at hand. */
lateinit var app: Application

/**
 * Where the look is kept, under FinaSU's keys. FinaSU uses SharedPreferences, but LSPosed moves those of a module to another folder, so the
 * settings would start over each time the module is turned on or off.
 */
internal object LookStore {
    private val file by lazy { PrivateSettings(app, "look.json") }
    private val values by lazy { (runCatching { file.readAll() }.getOrNull() ?: emptyMap()).ifEmpty { fromVersion1() }.toMutableMap() }

    operator fun get(key: String): String? = values[key]

    operator fun set(key: String, value: String?) {
        if (value == null) values.remove(key) else values[key] = value
        runCatching { file.writeAll(values) }
    }

    /** The settings of 1.0.0 that this look has too. */
    private fun fromVersion1(): Map<String, String> = runCatching {
        val old = JSONObject(PrivateSettings(app).getString("ui", null) ?: return emptyMap())
        mapOf(
            "color_mode" to listOf("system", "light", "dark").indexOf(old.optString("theme")).coerceAtLeast(0).toString(),
            "sounds" to old.optBoolean("sounds", true).toString(),
            "sound_preset" to old.optString("soundPreset"),
            "haptics" to old.optBoolean("haptics", true).toString(),
        )
    }.getOrDefault(emptyMap())
}

/** A stored setting. Whatever reads it while drawing a page follows its changes. */
class Setting<T>(private val key: String, initial: T, private val text: (T) -> String = { it.toString() }) {
    private var current by mutableStateOf(initial)

    operator fun getValue(owner: Any?, property: KProperty<*>): T = current
    operator fun setValue(owner: Any?, property: KProperty<*>, value: T) {
        current = value
        LookStore[key] = text(value)
    }
}

internal fun switch(key: String, default: Boolean) = Setting(key, LookStore[key]?.toBooleanStrictOrNull() ?: default)
internal fun number(key: String, default: Int) = Setting(key, LookStore[key]?.toIntOrNull() ?: default)
internal fun amount(key: String, default: Float) = Setting(key, LookStore[key]?.toFloatOrNull() ?: default)

/** One of [options], stored by its name. */
internal fun <T : Enum<T>> choice(key: String, options: List<T>, default: T, nameOf: (T) -> String = { it.name }): Setting<T> =
    Setting(key, options.firstOrNull { nameOf(it).equals(LookStore[key], ignoreCase = true) } ?: default, nameOf)
