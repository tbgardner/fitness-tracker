package io.github.tbgardner.fitness.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.github.tbgardner.fitness.shared.hint.DeviceHintStore
import io.github.tbgardner.fitness.shared.hint.HintStore

@Composable
internal actual fun rememberDeviceHintStore(): HintStore = remember { DeviceHintStore() }
