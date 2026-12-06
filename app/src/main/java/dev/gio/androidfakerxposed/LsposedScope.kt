package dev.gio.androidfakerxposed

import android.database.sqlite.SQLiteDatabase
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.TimeUnit

/** Which apps LSPosed hooks this module into, for the current Android user. */
internal sealed interface ScopeResult {
    data class Read(val moduleEnabled: Boolean, val apps: Set<String>) : ScopeResult

    /** No root, so LSPosed's settings could not be opened. */
    data object NoRoot : ScopeResult

    /** LSPosed's settings database is not where LSPosed keeps it. */
    data object NotFound : ScopeResult

    /** The database was there but could not be read. */
    data object Unreadable : ScopeResult
}

/**
 * Reads the scope from LSPosed's own database. It lives in /data/adb, so a root shell streams a copy into this
 * app's cache, where it is opened with SQLite and deleted again.
 */
internal object LsposedScope {
    const val DATABASE = "/data/adb/lspd/config/modules_config.db"
    private const val MAX_BYTES = 8 * 1024 * 1024

    /** Returns the bytes of a root-only file, or null when it does not exist or cannot be read. */
    fun interface RootReader {
        fun read(path: String): ByteArray?
    }

    fun read(reader: RootReader, workDir: File, module: String, user: Int): ScopeResult {
        val database = reader.read(DATABASE) ?: return ScopeResult.NotFound
        // Recent scope changes can still be in the write-ahead log.
        val wal = reader.read("$DATABASE-wal")

        val dir = File(workDir, "lsposed-scope")
        dir.deleteRecursively()
        dir.mkdirs()
        val copy = File(dir, "modules_config.db")
        return try {
            copy.writeBytes(database)
            if (wal != null) File(dir, "modules_config.db-wal").writeBytes(wal)
            SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                query(db, module, user)
            }
        } catch (_: Exception) {
            ScopeResult.Unreadable
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun query(db: SQLiteDatabase, module: String, user: Int): ScopeResult {
        val row = db.rawQuery("SELECT mid, enabled FROM modules WHERE module_pkg_name = ?", arrayOf(module))
        val (mid, enabled) = row.use {
            if (!it.moveToFirst()) return ScopeResult.Read(moduleEnabled = false, apps = emptySet())
            it.getLong(0) to (it.getInt(1) != 0)
        }
        val apps = mutableSetOf<String>()
        db.rawQuery(
            "SELECT app_pkg_name FROM scope WHERE mid = ? AND user_id = ?",
            arrayOf(mid.toString(), user.toString()),
        ).use { while (it.moveToNext()) apps += it.getString(0) }
        return ScopeResult.Read(enabled, apps)
    }

    /** `su -c cat`, with a timeout so a stuck root manager cannot hang the check. */
    val suReader = RootReader { path ->
        val process = runCatching { ProcessBuilder("su", "-c", "cat '$path'").start() }.getOrNull()
            ?: return@RootReader null
        val out = ByteArrayOutputStream()
        val pump = Thread {
            runCatching {
                process.inputStream.use { input ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0 || out.size() + n > MAX_BYTES) break
                        out.write(buffer, 0, n)
                    }
                }
            }
        }
        pump.start()
        val finished = process.waitFor(15, TimeUnit.SECONDS)
        if (!finished) process.destroyForcibly()
        pump.join(2000)
        if (finished && process.exitValue() == 0 && out.size() > 0) out.toByteArray() else null
    }
}
