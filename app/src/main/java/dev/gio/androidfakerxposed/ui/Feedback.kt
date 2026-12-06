/*
 * Interface sounds, touch vibration and toast messages, ported from Redmagic Tools (UiSounds,
 * UiHaptics and UiToast). The clips are its eight presets, synthesized by scripts/make_sounds.py
 * into res/raw as sfx_<preset>_<sound>.wav.
 */
package dev.gio.androidfakerxposed.ui

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.Toast
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLongArray

/** One style of the eight interface sounds. [key] names the files, so never change one. */
enum class SoundPreset(val key: String, val label: String) {
    CLASSIC("classic", "Classic"),
    SOFT("soft", "Soft"),
    GLASS("glass", "Glass"),
    WOOD("wood", "Wood"),
    BUBBLE("bubble", "Bubble"),
    RETRO("retro", "Retro"),
    SCIFI("scifi", "Sci-fi"),
    MECHANICAL("mechanical", "Mechanical"),
}

/**
 * Plays the chosen preset from a SoundPool loaded off the main thread, so a tap sounds at once. Each
 * sound has a minimum gap so a burst of events does not stack into noise, and a short sound is cut
 * off by the bigger sound that follows it (a row that opens a page plays the page sound, not both).
 */
@SuppressLint("StaticFieldLeak") // Holds only the application context, which lives as long as the process.
internal object UiSounds {
    enum class Sound(val key: String, val gapMs: Long, val short: Boolean = false) {
        /** Taps on rows, buttons, cards and choices. */
        CLICK("click", 60L, short = true),
        /** A slider passing a step. */
        TICK("tick", 45L, short = true),
        SWITCH_ON("switch_on", 80L, short = true),
        /** Lower than [SWITCH_ON], so the two are told apart by ear. */
        SWITCH_OFF("switch_off", 80L, short = true),
        /** Moving between tabs, and closing a page or drawer. */
        TAB("tab", 160L),
        /** A page or drawer opening. */
        PAGE_OPEN("page_open", 160L),
        /** Something finished. */
        SUCCESS("success", 160L),
        /** Something refused or failed. */
        ERROR("error", 300L),
    }

    /** Below full so the clips sit under media; the media volume scales this. */
    private const val GAIN = 0.8f

    private val loader = Executors.newSingleThreadExecutor { Thread(it, "ui-sfx-loader").apply { isDaemon = true } }
    private val player = Executors.newSingleThreadExecutor {
        Thread(it, "ui-sfx-player").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
        }
    }

    private val lastAt = AtomicLongArray(Sound.entries.size)
    private val loaded = ConcurrentHashMap.newKeySet<Int>()

    @Volatile private var samples: Map<Sound, Int> = emptyMap()
    @Volatile private var pool: SoundPool? = null
    @Volatile private var app: Context? = null
    @Volatile var enabled = true
        private set
    @Volatile private var preset = SoundPreset.BUBBLE

    /** A sample to play once it has loaded: the preview of a newly chosen preset. */
    @Volatile private var previewSample = 0

    /** Only touched on [player]'s thread. */
    private var clickStream = 0

    /** Loads [ui]'s preset in the background, once. */
    fun init(context: Context, ui: UiSettings) {
        synchronized(this) {
            if (app != null) return
            app = context.applicationContext
        }
        val app = context.applicationContext
        enabled = ui.sounds
        preset = ui.soundPreset
        val chosen = preset
        loader.execute {
            runCatching {
                // Media rather than sonification: the clips follow the media volume like any other app sound.
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val sp = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attrs).build()
                sp.setOnLoadCompleteListener { _, sampleId, status ->
                    if (status != 0) return@setOnLoadCompleteListener
                    loaded += sampleId
                    if (sampleId == previewSample) {
                        previewSample = 0
                        if (enabled) player.execute { runCatching { start(sp, Sound.SUCCESS, sampleId) } }
                    }
                }
                pool = sp
                load(app, sp, chosen, preview = false)
            }
        }
    }

    /** Follows [ui]. A new preset is loaded and, with [preview], heard once it is ready. */
    fun apply(ui: UiSettings, preview: Boolean) {
        enabled = ui.sounds
        val next = ui.soundPreset
        if (next == preset) {
            if (preview) play(Sound.SUCCESS)
            return
        }
        preset = next
        val app = app ?: return
        loader.execute {
            runCatching {
                val sp = pool ?: return@runCatching
                // A newer choice is already queued behind this one: leave the work to it.
                if (preset != next) return@runCatching
                load(app, sp, next, preview)
            }
        }
    }

    /** Runs on [loader]. Drops the old preset's samples and loads [preset]'s. */
    private fun load(app: Context, sp: SoundPool, preset: SoundPreset, preview: Boolean) {
        val old = samples
        samples = emptyMap()
        old.values.forEach { id ->
            loaded -= id
            runCatching { sp.unload(id) }
        }
        val next = HashMap<Sound, Int>()
        for (sound in Sound.entries) {
            val res = rawId(app, "sfx_${preset.key}_${sound.key}")
            if (res != 0) next[sound] = sp.load(app, res, 1)
        }
        if (preview) previewSample = next[Sound.SUCCESS] ?: 0
        samples = next
    }

    // Looked up by name since the preset is chosen at run time; res/raw/keep.xml keeps the files.
    @SuppressLint("DiscouragedApi")
    private fun rawId(app: Context, name: String) = app.resources.getIdentifier(name, "raw", app.packageName)

    /** Plays [sound] unless sounds are off or it played too recently. Never throws or blocks. */
    fun play(sound: Sound) {
        if (!enabled) return
        val sp = pool ?: return
        val sample = samples[sound] ?: return
        if (sample !in loaded) return
        val now = SystemClock.elapsedRealtime()
        val idx = sound.ordinal
        val prev = lastAt.get(idx)
        if (now - prev < sound.gapMs || !lastAt.compareAndSet(idx, prev, now)) return
        player.execute { runCatching { start(sp, sound, sample) } }
    }

    /** Runs on [player]. */
    private fun start(sp: SoundPool, sound: Sound, sample: Int) {
        if (sound.short) {
            // One short sound at a time: a fresh tap restarts it rather than layering.
            if (clickStream != 0) sp.stop(clickStream)
            clickStream = sp.play(sample, GAIN, GAIN, 1, 0, 1f)
        } else {
            // The bigger sound of the same action wins over its click.
            if (clickStream != 0) {
                sp.stop(clickStream)
                clickStream = 0
            }
            sp.play(sample, GAIN, GAIN, 2, 0, 1f)
        }
    }
}

/** Light touch vibration through Android's own haptic feedback, so it follows the system's Touch feedback. */
internal object UiHaptics {
    enum class Kind { TAP, TICK, TOGGLE_ON, TOGGLE_OFF, NAV, CONFIRM, REJECT }

    /** A fast slider drag passes steps quicker than a motor can usefully pulse. */
    private const val TICK_GAP_MS = 30L

    @Volatile var enabled = true
    @Volatile private var lastTickAt = 0L

    /** Main thread only. */
    fun perform(view: View?, kind: Kind) {
        if (view == null || !enabled) return
        if (kind == Kind.TICK) {
            val now = SystemClock.uptimeMillis()
            if (now - lastTickAt < TICK_GAP_MS) return
            lastTickAt = now
        }
        view.performHapticFeedback(constantFor(kind))
    }

    private fun constantFor(kind: Kind): Int {
        return when (kind) {
            Kind.TAP -> HapticFeedbackConstants.VIRTUAL_KEY
            Kind.TICK -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
            Kind.TOGGLE_ON -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.TOGGLE_ON
            } else {
                HapticFeedbackConstants.VIRTUAL_KEY
            }
            Kind.TOGGLE_OFF -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                HapticFeedbackConstants.TOGGLE_OFF
            } else {
                HapticFeedbackConstants.CLOCK_TICK
            }
            Kind.NAV -> HapticFeedbackConstants.CONTEXT_CLICK
            Kind.CONFIRM -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.VIRTUAL_KEY
            }
            Kind.REJECT -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.REJECT
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
        }
    }
}

/** What each kind of interaction sounds and feels like. */
internal object Feedback {
    /** Follows the Sounds and vibration settings. [preview] plays a newly picked preset. */
    fun apply(ui: UiSettings, preview: Boolean = false) {
        UiHaptics.enabled = ui.haptics
        UiSounds.apply(ui, preview)
    }

    fun tap(view: View?) {
        UiHaptics.perform(view, UiHaptics.Kind.TAP)
        UiSounds.play(UiSounds.Sound.CLICK)
    }

    /** Call after the switch's change has been applied, so turning sounds on is heard at once. */
    fun toggle(view: View?, on: Boolean) {
        UiHaptics.perform(view, if (on) UiHaptics.Kind.TOGGLE_ON else UiHaptics.Kind.TOGGLE_OFF)
        UiSounds.play(if (on) UiSounds.Sound.SWITCH_ON else UiSounds.Sound.SWITCH_OFF)
    }

    fun tick(view: View?) {
        UiHaptics.perform(view, UiHaptics.Kind.TICK)
        UiSounds.play(UiSounds.Sound.TICK)
    }

    /** Moving to another tab. */
    fun nav(view: View?) {
        UiHaptics.perform(view, UiHaptics.Kind.NAV)
        UiSounds.play(UiSounds.Sound.TAB)
    }

    fun pageOpen() = UiSounds.play(UiSounds.Sound.PAGE_OPEN)

    fun pageClose() = UiSounds.play(UiSounds.Sound.TAB)

    fun success(view: View?) {
        UiHaptics.perform(view, UiHaptics.Kind.CONFIRM)
        UiSounds.play(UiSounds.Sound.SUCCESS)
    }

    fun error(view: View?) {
        UiHaptics.perform(view, UiHaptics.Kind.REJECT)
        UiSounds.play(UiSounds.Sound.ERROR)
    }

    /**
     * A toast that is felt as well as read: a confirm tap and chime for a success, a reject buzz and
     * tone for an error. Errors stay up longer, since they usually say what to do next. Safe from any thread.
     */
    fun toast(context: Context, view: View?, message: String, success: Boolean) {
        val run = Runnable {
            if (success) success(view) else error(view)
            Toast.makeText(context.applicationContext, message, if (success) Toast.LENGTH_SHORT else Toast.LENGTH_LONG)
                .show()
        }
        if (Looper.myLooper() == Looper.getMainLooper()) run.run() else Handler(Looper.getMainLooper()).post(run)
    }
}

/**
 * Ticks, heard and felt, each time a slider's thumb crosses one of [buckets] even divisions of its
 * range. Reset when a drag ends, so the next drag's first value does not count as a step.
 */
internal class SliderTicker(private val buckets: Int = 20) {
    private var last: Int? = null

    fun onValue(view: View?, value: Float, range: ClosedFloatingPointRange<Float>) {
        val span = range.endInclusive - range.start
        if (span <= 0f) return
        val position = Math.round((value - range.start) / span * buckets)
        val previous = last
        last = position
        if (previous != null && previous != position) Feedback.tick(view)
    }

    fun reset() {
        last = null
    }
}
