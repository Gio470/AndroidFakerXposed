package dev.gio.fina.ui.screen.home

import androidx.compose.runtime.Immutable

enum class HomeStatus { Ready, Checking, Attention }

/** Everything the home page shows about the module, whichever layout draws it. */
@Immutable
data class HomeState(
    val status: HomeStatus,
    val title: String,
    val summary: String,
    /** How many checks passed. Blank while they run. */
    val passed: String,
    /** The first ones matter most. */
    val facts: List<HomeFact>,
) {
    val ready: Boolean get() = status == HomeStatus.Ready
}

@Immutable
data class HomeFact(val label: String, val value: String)
