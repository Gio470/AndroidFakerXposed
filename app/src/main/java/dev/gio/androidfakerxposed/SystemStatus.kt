package dev.gio.androidfakerxposed

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.gio.androidfakerxposed.core.RestartActions.Root
import dev.gio.androidfakerxposed.ui.*
import kotlinx.coroutines.delay

/** READY has no headline: the full ring and "2 of 2 checks passed" say it. */
private enum class Verdict(val headline: String?, val glyph: String) {
    SCANNING("Scanning…", Glyphs.SYNC),
    READY(null, Glyphs.SHIELD),
    ATTENTION("Needs attention", Glyphs.WARNING),
}

private enum class Check { PASS, FAIL, WAIT }

private class StatusLine(val glyph: String, val name: String, val value: String, val check: Check)

private fun check(ok: Boolean?) = when (ok) {
    true -> Check.PASS
    false -> Check.FAIL
    null -> Check.WAIT
}

/** Home's health card: an animated orb with the overall verdict, then one line per check. */
@Composable
internal fun SystemStatusCard(m: AppModel) {
    val c = MaterialTheme.colorScheme
    val context = LocalContext.current
    val motion = LocalUi.current.effectiveMotion != Motion.OFF
    val rootOk = m.rootOk
    val lsposedOk = m.lsposedOk
    val scopeOk = m.scopeOk
    val checks = listOf(rootOk, lsposedOk, scopeOk)
    val passed = checks.count { it == true }
    val verdict = when {
        null in checks -> Verdict.SCANNING
        passed == checks.size -> Verdict.READY
        else -> Verdict.ATTENTION
    }
    val time = DateFormat.getTimeFormat(context)
    val subline = when (verdict) {
        Verdict.SCANNING -> "Running checks"
        else -> "$passed of ${checks.size} checks passed"
    }
    val missing = m.outOfScope.orEmpty()
    val hint = when {
        verdict == Verdict.SCANNING -> null
        lsposedOk == false -> "Enable AndroidFakerXposed in LSPosed, add it and your apps to its scope, then reopen it."
        rootOk == false -> "Grant root to AndroidFakerXposed in your root manager to use Fast Reboot."
        m.scope == ScopeResult.NotFound -> "LSPosed's settings were not found. Check that LSPosed is installed."
        m.scope == ScopeResult.Unreadable -> "LSPosed's scope list could not be read. Run the checks again."
        missing.isNotEmpty() -> "In LSPosed, add ${names(m, missing)} to AndroidFakerXposed's scope, then reopen " +
            (if (missing.size == 1) "it." else "them.")
        else -> null
    }

    val lines = listOf(
        StatusLine(
            Glyphs.TERMINAL,
            "Root access",
            when (m.root) {
                null -> "Checking…"
                Root.GRANTED -> "Granted"
                Root.DENIED -> "Denied"
                Root.MISSING -> "Not found"
            },
            check(rootOk),
        ),
        StatusLine(
            Glyphs.MODULE,
            "LSPosed module",
            when {
                lsposedOk == null -> "Checking…"
                m.hooked -> "Active"
                m.lsposed -> "Enabled"
                else -> "Not enabled"
            },
            check(lsposedOk),
        ),
        StatusLine(
            Glyphs.APPS,
            "App scope",
            when (val scope = m.scope) {
                null -> "Checking…"
                ScopeResult.NoRoot -> "Needs root"
                ScopeResult.NotFound -> "Not found"
                ScopeResult.Unreadable -> "Unreadable"
                is ScopeResult.Read -> when {
                    m.closableApps.isEmpty() -> "No apps on"
                    missing.isEmpty() -> "All ${count(m.closableApps.size, "app")}"
                    else -> "${missing.size} missing"
                }
            },
            check(scopeOk),
        ),
    )

    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier
            .padding(bottom = 8.dp)
            .fillMaxWidth()
            .cardSurface(Faker.extras.tinted, shape)
            .clip(shape)
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusOrb(verdict, passed, motion)
            Column(Modifier.weight(1f).padding(start = 16.dp)) {
                AnimatedContent(
                    verdict,
                    transitionSpec = {
                        if (!motion) {
                            fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                        } else {
                            (slideInVertically(spring(0.7f, 400f)) { it / 2 } + fadeIn(tween(220))) togetherWith
                                (slideOutVertically(tween(180)) { -it / 2 } + fadeOut(tween(180))) using
                                SizeTransform(clip = false)
                        }
                    },
                    label = "verdict",
                ) { v ->
                    if (v.headline != null) Text(
                        v.headline,
                        color = c.onSurface,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.01).em,
                        maxLines = 1,
                    )
                }
                Text(
                    subline,
                    Modifier.padding(top = 2.dp),
                    color = c.onPrimaryContainer,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                )
                val checkedAt = m.checkedAt
                if (checkedAt != null && verdict != Verdict.SCANNING) {
                    Text(
                        "Checked at ${time.format(checkedAt)}",
                        Modifier.padding(top = 2.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = c.onSurfaceVariant,
                    )
                }
            }
        }

        Column(
            Modifier
                .padding(top = 16.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(c.surfaceContainer.copy(alpha = 0.7f)),
        ) {
            lines.forEachIndexed { i, line ->
                if (i > 0) {
                    Box(
                        Modifier
                            .padding(start = 58.dp, end = 14.dp)
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(c.outlineVariant.copy(alpha = 0.35f)),
                    )
                }
                StatusRow(line, i, m.checkedAt, motion)
            }
        }

        var lastHint by remember { mutableStateOf("") }
        if (hint != null) lastHint = hint
        AnimatedVisibility(
            hint != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Row(
                Modifier
                    .padding(top = 10.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.errorContainer)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(Glyphs.WARNING, 14.sp, c.onErrorContainer)
                Text(
                    lastHint,
                    Modifier.padding(start = 12.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = c.onErrorContainer,
                )
            }
        }

        FakerButton(
            if (m.checking) "Checking…" else "Run checks again",
            m::checkStatus,
            Modifier.fillMaxWidth().padding(top = 14.dp),
            kind = ButtonKind.TONAL,
            glyph = Glyphs.SYNC,
            enabled = !m.checking,
        )
    }
}

/** A ring that fills per passed check around a slowly turning badge; it spins and sweeps while scanning. */
@Composable
private fun StatusOrb(verdict: Verdict, passed: Int, motion: Boolean) {
    val c = MaterialTheme.colorScheme
    val tone by animateColorAsState(
        when (verdict) {
            Verdict.SCANNING -> c.secondary
            Verdict.READY -> c.primary
            Verdict.ATTENTION -> c.error
        },
        tween(450),
        label = "tone",
    )
    val onTone by animateColorAsState(
        when (verdict) {
            Verdict.SCANNING -> c.onSecondary
            Verdict.READY -> c.onPrimary
            Verdict.ATTENTION -> c.onError
        },
        tween(450),
        label = "onTone",
    )
    val progress by animateFloatAsState(
        if (verdict == Verdict.SCANNING) 0f else passed / 2f,
        if (motion) spring(0.6f, 90f) else tween(0),
        label = "progress",
    )

    // Degrees per second: fast while scanning, a slow drift once done.
    val speed by animateFloatAsState(if (verdict == Verdict.SCANNING) 300f else 18f, tween(700), label = "speed")
    var angle by remember { mutableFloatStateOf(0f) }
    if (motion) {
        LaunchedEffect(Unit) {
            var last = withInfiniteAnimationFrameNanos { it }
            while (true) {
                withInfiniteAnimationFrameNanos { now ->
                    angle = (angle + speed * (now - last) / 1_000_000_000f) % 360f
                    last = now
                }
            }
        }
    }
    val pulse = if (motion && verdict != Verdict.SCANNING) {
        rememberInfiniteTransition(label = "pulse")
            .animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "pulse")
            .value
    } else {
        -1f
    }

    Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 5.dp.toPx()
            val ring = size.minDimension / 2 - stroke / 2
            if (pulse >= 0f) {
                for (k in 0..1) {
                    val p = (pulse + k * 0.5f) % 1f
                    drawCircle(
                        tone.copy(alpha = (1f - p) * 0.3f),
                        radius = ring * (0.62f + 0.38f * p),
                        style = Stroke(2.dp.toPx()),
                    )
                }
            }
            drawCircle(tone.copy(alpha = 0.16f), ring, style = Stroke(stroke))
            val arc = Stroke(stroke, cap = StrokeCap.Round)
            val topLeft = center.copy(x = center.x - ring, y = center.y - ring)
            val box = androidx.compose.ui.geometry.Size(ring * 2, ring * 2)
            if (verdict == Verdict.SCANNING) {
                drawArc(tone, angle * 1.4f - 90f, 70f, false, topLeft, box, style = arc)
            } else if (progress > 0.001f) {
                drawArc(tone, -90f, 360f * progress, false, topLeft, box, style = arc)
            }
        }
        Box(
            Modifier
                .size(58.dp)
                .graphicsLayer { rotationZ = angle }
                .clip(CookieShape(Cookie.SOFT_BURST))
                .background(tone),
        )
        AnimatedContent(
            verdict,
            transitionSpec = {
                if (!motion) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    (scaleIn(spring(0.45f, 500f), 0.4f) + fadeIn(tween(150))) togetherWith
                        (scaleOut(tween(120), 0.4f) + fadeOut(tween(120)))
                }
            },
            label = "glyph",
        ) { v ->
            Glyph(
                v.glyph,
                22.sp,
                onTone,
                if (v == Verdict.SCANNING) Modifier.graphicsLayer { rotationZ = angle * 1.4f } else Modifier,
            )
        }
    }
}

/** Slides in after the ones above it each time a check finishes. */
@Composable
private fun StatusRow(line: StatusLine, index: Int, revision: Long?, motion: Boolean) {
    val c = MaterialTheme.colorScheme
    val appear = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(revision, motion) {
        if (!motion) {
            appear.snapTo(1f)
        } else {
            appear.snapTo(0f)
            delay(60L * index)
            appear.animateTo(1f, spring(0.72f, 320f))
        }
    }
    val color by animateColorAsState(
        when (line.check) {
            Check.PASS -> c.primary
            Check.FAIL -> c.error
            Check.WAIT -> c.onSurfaceVariant
        },
        tween(350),
        label = "check",
    )

    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = appear.value.coerceIn(0f, 1f)
                translationX = (1f - appear.value) * 28.dp.toPx()
            }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(color.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Glyph(line.glyph, 14.sp, color)
        }
        Text(
            line.name,
            Modifier.padding(start = 12.dp, end = 12.dp),
            style = MaterialTheme.typography.titleSmall,
            color = c.onSurface,
            maxLines = 1,
        )
        Text(
            line.value,
            Modifier.weight(1f),
            style = MaterialTheme.typography.labelLarge,
            color = color,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        StatusLight(line.check, color, motion)
    }
}

/** Blinks while waiting and pops when a result lands. */
@Composable
private fun StatusLight(check: Check, color: Color, motion: Boolean) {
    val pop = remember { Animatable(1f) }
    LaunchedEffect(check) {
        if (motion && check != Check.WAIT) {
            pop.snapTo(0.3f)
            pop.animateTo(1f, spring(0.35f, 600f))
        }
    }
    val blink = if (motion && check == Check.WAIT) {
        rememberInfiniteTransition(label = "blink")
            .animateFloat(0.25f, 1f, infiniteRepeatable(tween(550), RepeatMode.Reverse), label = "blink")
            .value
    } else {
        1f
    }
    Box(
        Modifier
            .padding(start = 10.dp)
            .size(8.dp)
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
                alpha = blink
            }
            .clip(CircleShape)
            .background(color),
    )
}

/** "ChatGPT", "ChatGPT and Maps", or "ChatGPT, Maps and 3 more". */
private fun names(m: AppModel, pkgs: List<String>): String {
    val labels = pkgs.map(m::label)
    return when {
        labels.size == 1 -> labels[0]
        labels.size <= 3 -> labels.dropLast(1).joinToString(", ") + " and " + labels.last()
        else -> labels.take(2).joinToString(", ") + " and ${labels.size - 2} more"
    }
}
