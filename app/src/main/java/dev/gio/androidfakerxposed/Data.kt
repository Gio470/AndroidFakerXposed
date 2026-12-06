package dev.gio.androidfakerxposed

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import dev.gio.androidfakerxposed.core.BuildFields
import dev.gio.androidfakerxposed.core.Fields
import dev.gio.androidfakerxposed.ui.UiSettings
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** One app's fake identity: the values it reports and which of them are switched on. */
internal data class Identity(val id: String, val values: Map<String, String>, val enabled: Set<String>)

/** Every app's identity, and the apps AndroidFakerXposed is on for. Turning an app off keeps its identity. */
internal data class AppState(val identities: Map<String, Identity>, val active: Set<String>, val revision: Long) {
    companion object {
        const val MAX_APPS = 150
    }
}

internal data class DevicePreset(val name: String, val values: Map<String, String>)

private fun device(brand: String, manufacturer: String, model: String, device: String, product: String, board: String, hardware: String) =
    mapOf(
        "brand" to brand, "manufacturer" to manufacturer, "model" to model, "device" to device,
        "product" to product, "board" to board, "hardware" to hardware
    )

internal val devicePresets = listOf(
    DevicePreset("Pixel 8", device("google", "Google", "Pixel 8", "shiba", "shiba", "shiba", "shiba")),
    DevicePreset("Pixel 7", device("google", "Google", "Pixel 7", "panther", "panther", "panther", "panther")),
    DevicePreset("Galaxy S23", device("samsung", "samsung", "SM-S911B", "dm1q", "dm1qxxx", "kalama", "qcom"))
)

internal data class CarrierPreset(val name: String, val code: String, val iso: String)

internal val carrierPresets = listOf(
    CarrierPreset("Test network", "99901", "zz"),
    CarrierPreset("T-Mobile US", "310260", "us"),
    CarrierPreset("Vodafone UK", "23415", "gb"),
    CarrierPreset("Telekom DE", "26201", "de"),
    CarrierPreset("Jio India", "405840", "in")
)

/** A starting value for [key]: random where possible, the test carrier, or this phone's own Build value. */
private fun defaultValue(key: String): String {
    if (Fields.canRandomize(key)) return Fields.random(key)
    when (key) {
        "operator" -> return "99901"
        "operator_name" -> return "Test network"
        "country" -> return "zz"
    }
    val real = runCatching {
        val binding = requireNotNull(BuildFields.ALL[key])
        val owner = if (binding.owner == "version") Build.VERSION::class.java else Build::class.java
        owner.getField(binding.name).get(null).toString()
    }.getOrNull()
    return real?.let { runCatching { Fields.normalize(key, it) }.getOrNull() }
        ?: if (key == "sdk") "${Build.VERSION.SDK_INT.coerceIn(21, 99)}" else "unknown"
}

internal fun newIdentity() = Identity(
    UUID.randomUUID().toString(),
    Fields.ALL.associate { it.key to defaultValue(it.key) },
    Fields.ALL.filter { it.enabledByDefault }.map { it.key }.toSet()
)

/** New random values for every randomizable field (or just [key]), with the IMSI kept on the operator. */
internal fun Identity.randomized(key: String? = null): Identity {
    val next = values.toMutableMap()
    for (spec in Fields.ALL) {
        if ((key == null || spec.key == key) && Fields.canRandomize(spec.key)) next[spec.key] = Fields.random(spec.key)
    }
    if (key == null || key == "imsi") {
        val operator = requireNotNull(next["operator"])
        next["imsi"] = operator + requireNotNull(next["imsi"]).takeLast(15 - operator.length)
    }
    return copy(values = next)
}

internal object StateCodec {
    private const val FORMAT = "androidfakerxposed.profiles"
    private const val LIMIT = 1_048_576

    fun encode(s: AppState): String {
        val apps = JSONObject()
        for ((pkg, identity) in s.identities) {
            apps.put(pkg, JSONObject()
                .put("id", identity.id)
                .put("on", pkg in s.active)
                .put("values", JSONObject(identity.values))
                .put("enabled", JSONArray(identity.enabled.toList())))
        }
        return JSONObject().put("format", FORMAT).put("schema", 2).put("revision", s.revision).put("apps", apps).toString()
    }

    /**
     * Reads saved state. With [repair], a value that no longer validates (for example an SDK level newer
     * than this build knew) is replaced and switched off instead of failing the whole load.
     */
    fun decode(text: String, repair: Boolean = false): AppState {
        require(text.length <= LIMIT) { "Saved data exceeds 1 MiB" }
        val json = JSONObject(text)
        require(json.optString("format") == FORMAT && json.getInt("schema") == 2) { "Unsupported saved data" }
        val apps = json.getJSONObject("apps")
        require(apps.length() <= AppState.MAX_APPS) { "Too many apps" }
        val identities = apps.keys().asSequence().associateWith { pkg -> readIdentity(apps.getJSONObject(pkg), repair) }
        require(identities.keys.all(Fields::validPackage)) { "Invalid app" }
        require(identities.values.map { it.id }.distinct().size == identities.size) { "Duplicate identity IDs" }
        val active = identities.keys.filter { apps.getJSONObject(it).optBoolean("on") }.toSet()
        return AppState(identities, active, json.optLong("revision", 0))
    }

    private fun readIdentity(o: JSONObject, repair: Boolean): Identity {
        val id = o.getString("id").also { UUID.fromString(it) }
        val data = o.getJSONObject("values")
        require(data.keys().asSequence().all { key -> Fields.ALL.any { it.key == key } }) { "Unknown field" }
        val list = o.getJSONArray("enabled")
        val enabled = (0 until list.length()).map { list.getString(it) }.toMutableSet()
        require(enabled.all { key -> Fields.ALL.any { it.key == key } }) { "Unknown enabled field" }
        val values = Fields.ALL.associate { spec ->
            val value = runCatching { Fields.normalize(spec.key, data.getString(spec.key)) }.getOrElse { error ->
                if (!repair) throw error
                enabled -= spec.key
                defaultValue(spec.key)
            }
            spec.key to value
        }
        return Identity(id, values, enabled)
    }
}

/** One line in the Logs tab. [kind] picks its icon: app, ids, reboot or lsposed. */
internal data class LogEntry(val time: Long, val kind: String, val text: String)

internal object LogCodec {
    const val LIMIT = 300

    fun encode(entries: List<LogEntry>): String =
        JSONArray(entries.take(LIMIT).map { JSONObject().put("t", it.time).put("k", it.kind).put("m", it.text) }).toString()

    fun decode(text: String): List<LogEntry> {
        val array = JSONArray(text)
        return (0 until minOf(array.length(), LIMIT)).map { i ->
            val o = array.getJSONObject(i)
            LogEntry(o.getLong("t"), o.getString("k"), o.getString("m"))
        }
    }
}

internal class Store(private val context: Context) {
    private val prefs = PrivateSettings(context)

    /**
     * The saved state, repaired where single values no longer validate. Data that cannot be read at all
     * is kept under "state.unreadable" and the app starts empty instead of crashing.
     */
    fun read(): AppState = synchronized(lock) {
        val text = prefs.getString("state", null)
        cachedState?.let { if (text == cachedText) return@synchronized it }
        val state = text?.let { runCatching { StateCodec.decode(it, repair = true) }.getOrNull() }
        if (text != null && state != null) {
            cachedState = state
            cachedText = text
            return@synchronized state
        }
        val empty = AppState(emptyMap(), emptySet(), System.currentTimeMillis())
        val encoded = StateCodec.encode(empty)
        prefs.write(if (text != null) mapOf("state" to encoded, "state.unreadable" to text) else mapOf("state" to encoded))
        cachedState = empty
        cachedText = encoded
        empty
    }

    fun save(state: AppState): AppState = synchronized(lock) {
        val revision = maxOf(System.currentTimeMillis(), read().revision + 1)
        val next = StateCodec.decode(StateCodec.encode(state)).copy(revision = revision)
        val encoded = StateCodec.encode(next)
        prefs.write(mapOf("state" to encoded))
        cachedText = encoded
        cachedState = next
        next
    }

    fun readUi(): UiSettings = UiSettings.decode(prefs.getString("ui", null))
    fun writeUi(ui: UiSettings) = prefs.write(mapOf("ui" to ui.encode()))

    fun readLog(): List<LogEntry> = runCatching { LogCodec.decode(prefs.getString("log", null) ?: "[]") }.getOrDefault(emptyList())
    fun writeLog(entries: List<LogEntry>) = prefs.write(mapOf("log" to LogCodec.encode(entries)))

    fun publish(): Publication = synchronized(lock) { HookPublication.publish(context, read()) }

    private companion object {
        val lock = Any()
        var cachedText: String? = null
        var cachedState: AppState? = null
    }
}

internal data class InstalledApp(val pkg: String, val label: String, val system: Boolean)

/** Installed user-space apps, sorted by name. */
internal fun installedApps(context: Context): List<InstalledApp> {
    val pm = context.packageManager
    return pm.getInstalledApplications(0)
        .filter { Fields.validPackage(it.packageName) && it.uid % 100000 >= 10000 }
        .map { InstalledApp(it.packageName, pm.getApplicationLabel(it).toString(), it.flags and ApplicationInfo.FLAG_SYSTEM != 0) }
        .sortedBy { it.label.lowercase() }
}
