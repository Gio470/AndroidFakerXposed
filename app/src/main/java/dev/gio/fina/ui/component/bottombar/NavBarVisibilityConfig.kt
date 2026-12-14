package dev.gio.fina.ui.component.bottombar

import dev.gio.fina.data.switch

/** Which tabs the navigation bar offers. Home and settings always stay, so it can never end up empty. */
object NavBarVisibilityConfig {
    private var apps by switch("show_nav_superuser", true)
    private var logs by switch("show_nav_kpm", true)

    /** The tabs the user may hide, in bar order. */
    val hideable = listOf(BottomBarDestination.Apps, BottomBarDestination.Logs)

    fun isVisible(destination: BottomBarDestination): Boolean = when (destination) {
        BottomBarDestination.Apps -> apps
        BottomBarDestination.Logs -> logs
        else -> true
    }

    fun setVisible(destination: BottomBarDestination, visible: Boolean) {
        when (destination) {
            BottomBarDestination.Apps -> apps = visible
            BottomBarDestination.Logs -> logs = visible
            else -> Unit
        }
    }

    fun visibleDestinations(): List<BottomBarDestination> = BottomBarDestination.entries.filter(::isVisible)
}
