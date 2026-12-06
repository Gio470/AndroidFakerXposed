/* Ported from Redmagic Tools' BarCollapseState. */
package dev.gio.androidfakerxposed.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * How far the tab bar has folded down to the single bubble it leaves: 0 is fully out, 1 fully folded.
 *
 * The scroll does not move the bar. It moves where the bar is heading ([target]), and the bar follows
 * that on a spring ([progress]). Dragged slowly, the two stay together and the bar tracks the finger;
 * flung, the bar still takes a spring's time to get there. Each new target picks the spring up at the
 * speed it was already moving, so a change of direction bends the motion instead of restarting it.
 */
@Stable
internal class BarCollapseState {
    private val animation = Animatable(0f, RestThreshold)

    /** Where the bar is now. A little under 0 at the end of an unfold: the spring's overshoot is the bounce. */
    val progress: Float get() = animation.value

    /** Where the bar is heading: 0 out, 1 folded, between the two while the scroll is deciding. */
    var target = 0f
        private set

    /** How far along the scroll's track the content is, in dp: the fold with a dead stretch at each end. */
    private var travel = 0f

    /** Set by the bar's composition, which owns the frame clock the spring runs on. */
    internal var scope: CoroutineScope? = null
        set(value) {
            field = value
            follow()
        }

    private var following: Job? = null
    private var followed = 0f

    /** The content moved by [deltaDp], positive for scrolling down. */
    fun scrollBy(deltaDp: Float) {
        if (deltaDp == 0f) return
        travel = (travel + deltaDp).coerceIn(0f, TravelDp)
        target = ((travel - SlopDp) / FoldDp).coerceIn(0f, 1f)
        follow()
    }

    /** Sends the bar all the way to one end, from wherever it is. */
    fun settle(collapsed: Boolean) {
        travel = if (collapsed) TravelDp else 0f
        target = if (collapsed) 1f else 0f
        follow()
    }

    private fun follow() {
        val scope = scope ?: return
        val to = target
        val running = following?.isActive == true
        if (running && followed == to) return
        if (!running && animation.value == to) return
        followed = to
        // Folding lands dead on: a bubble that wobbles in size reads as a glitch. Unfolding runs a
        // little past, so the bar arrives with some weight and settles back.
        val spec = if (to > animation.value) FoldSpring else UnfoldSpring
        // Not cancelled first: the new run takes the old one's speed as it starts.
        following = scope.launch { animation.animateTo(to, spec) }
    }

    private companion object {
        /** Scroll that folds the bar from one end to the other. */
        const val FoldDp = 72f

        /** Scroll ignored at each end before the bar starts to leave it. */
        const val SlopDp = 12f

        const val TravelDp = FoldDp + SlopDp * 2f

        const val RestThreshold = 0.0005f

        val FoldSpring = spring(dampingRatio = 1f, stiffness = 420f, visibilityThreshold = RestThreshold)
        val UnfoldSpring = spring(dampingRatio = 0.72f, stiffness = 380f, visibilityThreshold = RestThreshold)
    }
}

/** The bar the current page's scroll folds; null where there is none. */
internal val LocalBarCollapse = staticCompositionLocalOf<BarCollapseState?> { null }

/** Folds the bar as this scrolling content moves: down folds it, up brings it back. */
@Composable
internal fun Modifier.foldsBar(): Modifier {
    val collapse = LocalBarCollapse.current ?: return this
    val density = LocalDensity.current.density
    val connection = remember(collapse, density) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // Content moving up (scrolling down) arrives as a negative y.
                collapse.scrollBy(-consumed.y / density)
                return Offset.Zero
            }
        }
    }
    return nestedScroll(connection)
}
