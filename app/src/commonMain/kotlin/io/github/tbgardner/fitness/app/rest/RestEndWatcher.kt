@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.rest

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import io.github.tbgardner.fitness.app.LocalClock
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/** A zero seen later than this after the end moment was not reached on screen: the app slept (a hidden tab, a phone that was asleep). */
private val LATEST_ON_SCREEN = 2.seconds

/**
 * Tells the [keeper] when the zero of its rest is reached while the app is on screen (ARCH-006 D-1), on any screen of the signed-in
 * session. A rest that is already over when the app opens, or returns, is never reported: it is shown as over, without a flash and
 * without a vibration. Draws nothing.
 */
@Suppress("DEPRECATION")
@Composable
internal fun RestEndWatcher(keeper: RestKeeper) {
    val clock = LocalClock.current
    var paused by remember { mutableStateOf(false) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) paused = true
            if (event == Lifecycle.Event.ON_RESUME) paused = false
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val rest = keeper.rest
    LaunchedEffect(rest, paused, clock) {
        if (rest == null || paused) return@LaunchedEffect
        // Already over: shown as over, nothing more.
        if (rest.endsAt <= clock.now()) return@LaunchedEffect
        while (true) {
            val left = (rest.endsAt - clock.now()).inWholeMilliseconds
            if (left <= 0) break
            // Until the rounded-up second changes, as the row does.
            delay(((left % 1000).let { if (it == 0L) 1000L else it } + 1).milliseconds)
        }
        val now = clock.now()
        if (now - rest.endsAt <= LATEST_ON_SCREEN) keeper.reachedZero(rest, now)
    }
}
