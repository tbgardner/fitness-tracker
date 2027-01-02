package io.github.tbgardner.fitness.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import io.github.tbgardner.fitness.shared.hint.HintStore
import io.github.tbgardner.fitness.shared.hint.InMemoryHintStore

/** The platform's hint store (ARCH-010 §3.1), created like the draft store: Android needs the app's `Context`. */
@Composable
internal expect fun rememberDeviceHintStore(): HintStore

/** The hint store of the app. Nothing reads it yet; the screens that show hints do (ARCH-010 D-7). */
internal val LocalHintStore = compositionLocalOf<HintStore> { InMemoryHintStore() }
