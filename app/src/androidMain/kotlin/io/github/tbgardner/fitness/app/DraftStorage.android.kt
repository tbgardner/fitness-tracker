package io.github.tbgardner.fitness.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.github.tbgardner.fitness.shared.draft.DeviceDraftStore
import io.github.tbgardner.fitness.shared.draft.DraftStore

@Composable
internal actual fun rememberDeviceDraftStore(): DraftStore {
    val context = LocalContext.current.applicationContext
    return remember(context) { DeviceDraftStore(context) }
}
