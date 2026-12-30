package io.github.tbgardner.fitness.app.rest

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.github.tbgardner.fitness.shared.rest.DeviceTimerStore
import io.github.tbgardner.fitness.shared.rest.TimerStore

@Composable
internal actual fun rememberDeviceTimerStore(): TimerStore {
    val context = LocalContext.current.applicationContext
    return remember(context) { DeviceTimerStore(context) }
}
