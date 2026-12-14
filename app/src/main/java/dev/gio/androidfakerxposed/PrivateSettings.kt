package dev.gio.androidfakerxposed

import android.content.Context
import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException

private const val LIMIT = 2_097_152

/** Owner-only key/value file. LSPosed redirects getSharedPreferences for modules, so this avoids it. */
internal class PrivateSettings(context: Context, name: String = "settings.json") {
    private val file = AtomicFile(File(context.noBackupFilesDir, name))

    fun getString(key: String, fallback: String?): String? = synchronized(lock) { read()[key] ?: fallback }

    fun write(values: Map<String, String>) = synchronized(lock) { save(read() + values) }

    fun readAll(): Map<String, String> = synchronized(lock) { read() }

    fun writeAll(values: Map<String, String>) = synchronized(lock) { save(values) }

    private fun read(): Map<String, String> {
        val bytes = try {
            file.openRead().use { it.readBytes() }
        } catch (_: FileNotFoundException) {
            return emptyMap()
        }
        require(bytes.size <= LIMIT) { "Settings file is too large" }
        val values = JSONObject(bytes.toString(Charsets.UTF_8)).getJSONObject("values")
        return values.keys().asSequence().associateWith { values.getString(it) }
    }

    private fun save(values: Map<String, String>) {
        val bytes = JSONObject()
            .put("schema", 1)
            .put("values", JSONObject(values))
            .toString()
            .toByteArray(Charsets.UTF_8)
        require(bytes.size <= LIMIT) { "Settings file is too large" }
        val stream = file.startWrite()
        try {
            // 0x180 is 0600: owner read/write only.
            android.system.Os.fchmod(stream.fd, 0x180)
            stream.write(bytes)
            file.finishWrite(stream)
        } catch (error: Throwable) {
            file.failWrite(stream)
            throw error
        }
    }

    private companion object {
        val lock = Any()
    }
}
