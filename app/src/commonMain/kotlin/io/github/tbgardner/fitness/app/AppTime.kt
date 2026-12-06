@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * The current time for every screen (FLC-003). [App] provides it: the apps use the system clock, ui tests a fixed one
 * (TST-001 ui level: time comes from an injectable clock; TC-4.2.1). Screens read it from here and never call the system
 * clock themselves.
 */
val LocalClock = staticCompositionLocalOf<Clock> { Clock.System }

/** The time zone for every screen (FLC-003), provided by [App] like [LocalClock]: the device's zone in the apps. */
val LocalTimeZone = staticCompositionLocalOf<TimeZone> { TimeZone.currentSystemDefault() }

/** Provides [clock] and [timeZone] to [content] as [LocalClock] and [LocalTimeZone] (used by [App]). */
@Composable
fun ProvideAppTime(clock: Clock, timeZone: TimeZone, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalClock provides clock, LocalTimeZone provides timeZone, content = content)
}
