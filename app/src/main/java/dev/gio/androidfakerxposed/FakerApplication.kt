package dev.gio.androidfakerxposed

import android.app.Application
import com.itos.coui.material3.CouiMaterial3Style
import com.itos.coui.theme.Coui
import dev.gio.fina.data.app

class FakerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        app = this
        Coui.initialize(defaultStyle = CouiMaterial3Style())
    }
}
