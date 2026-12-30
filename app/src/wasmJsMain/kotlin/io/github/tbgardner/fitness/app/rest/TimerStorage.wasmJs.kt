package io.github.tbgardner.fitness.app.rest

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.github.tbgardner.fitness.shared.rest.DeviceTimerStore
import io.github.tbgardner.fitness.shared.rest.TimerStore

@Composable
internal actual fun rememberDeviceTimerStore(): TimerStore = remember { DeviceTimerStore() }
