package dev.gio.fina.ui.theme

import androidx.annotation.StringRes
import dev.gio.fina.data.LookStore
import dev.gio.fina.data.app
import dev.gio.androidfakerxposed.R
import android.graphics.Typeface
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontFamily
import java.io.File

enum class FontMode(@get:StringRes val label: Int) { SYSTEM_DEFAULT(R.string.font_mode_system), CUSTOM(R.string.font_mode_custom) }

/** The app's font: the platform's, or a file the user picked. */
object FontConfig {
    private const val TAG = "FontConfig"
    private const val KEY_MODE = "font_mode"
    private const val KEY_FILE = "custom_font_path"

    var fontMode: FontMode by mutableStateOf(FontMode.SYSTEM_DEFAULT)
        private set

    var customFontFilename: String? by mutableStateOf(null)
        private set

    private var customFont: FontFamily? = null

    fun load() {
        val name = LookStore[KEY_FILE]
        customFont = name?.let { read(File(app.filesDir, it)) }
        customFontFilename = name.takeIf { customFont != null }
        fontMode = if (customFont != null && LookStore[KEY_MODE] == FontMode.CUSTOM.name) FontMode.CUSTOM else FontMode.SYSTEM_DEFAULT
    }

    fun use(mode: FontMode) {
        fontMode = mode
        save()
    }

    /** Copies the picked font and switches to it. False when the file is not a font. */
    fun saveFontFile(uri: Uri): Boolean {
        val file = File(app.filesDir, "custom_font_${System.currentTimeMillis()}.ttf")
        val copied = runCatching {
            app.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use(input::copyTo) }
        }.isSuccess
        val font = if (copied) read(file) else null
        if (font == null) {
            file.delete()
            return false
        }
        customFontFilename?.let { File(app.filesDir, it).delete() }
        customFont = font
        customFontFilename = file.name
        fontMode = FontMode.CUSTOM
        save()
        return true
    }

    /** COUI's own default is the plain sans-serif font. */
    val fontFamily: FontFamily
        get() = customFont?.takeIf { fontMode == FontMode.CUSTOM } ?: FontFamily.SansSerif

    private fun read(file: File): FontFamily? = runCatching { FontFamily(Typeface.createFromFile(file)) }
        .onFailure { Log.w(TAG, "Unreadable font file", it) }
        .getOrNull()

    private fun save() {
        LookStore[KEY_MODE] = fontMode.name
        LookStore[KEY_FILE] = customFontFilename
    }
}
