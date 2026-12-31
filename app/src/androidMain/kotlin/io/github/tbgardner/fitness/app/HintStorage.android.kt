package io.github.tbgardner.fitness.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.github.tbgardner.fitness.shared.hint.DeviceHintStore
import io.github.tbgardner.fitness.shared.hint.HintStore

@Composable
internal actual fun rememberDeviceHintStore(): HintStore {
    val context = LocalContext.current.applicationContext
    return remember(context) { DeviceHintStore(context) }
}
