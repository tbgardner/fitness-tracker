package io.github.tbgardner.fitness.app.rest

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import io.github.tbgardner.fitness.shared.rest.InMemoryTimerStore
import io.github.tbgardner.fitness.shared.rest.TimerStore

/**
 * The platform's timer store of ARCH-006 §3.1, beside the drafts: Android no-backup folder, iOS Application Support, web
 * localStorage. Each platform builds it its own way (Android needs the app's `Context`), so it is created here.
 */
@Composable
internal expect fun rememberDeviceTimerStore(): TimerStore

/** The timer store of the app. Read and written by the rest keeper of ARCH-006 §3.1. */
internal val LocalTimerStore = compositionLocalOf<TimerStore> { InMemoryTimerStore() }
