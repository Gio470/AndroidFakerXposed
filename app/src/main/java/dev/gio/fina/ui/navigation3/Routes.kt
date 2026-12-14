package dev.gio.fina.ui.navigation3

import androidx.navigation3.runtime.NavKey
import dev.gio.fina.ui.component.bottombar.BottomBarDestination
import kotlinx.serialization.Serializable

/** Every page the back stack can hold. The tabs all live inside [Main]. */
@Serializable
sealed interface Route : NavKey {
    @Serializable data object Main : Route

    /** A tab that Settings hides, opened as a page. */
    @Serializable data class Tab(val tab: BottomBarDestination) : Route

    /** One app's fake IDs. */
    @Serializable data class App(val pkg: String) : Route

    /** One settings category. `key` matches [dev.gio.fina.ui.component.settings.SettingsCategory.key]. */
    @Serializable data class SettingsCategory(val key: String) : Route
    @Serializable data object ColorPalette : Route
    @Serializable data object About : Route
    @Serializable data object Licenses : Route

    /** One license text. `file` is its name in `assets/licenses`. */
    @Serializable data class LicenseText(val file: String) : Route
}
