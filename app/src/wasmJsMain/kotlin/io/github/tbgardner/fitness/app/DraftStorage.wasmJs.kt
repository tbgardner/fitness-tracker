package io.github.tbgardner.fitness.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.github.tbgardner.fitness.shared.draft.DeviceDraftStore
import io.github.tbgardner.fitness.shared.draft.DraftStore

@Composable
internal actual fun rememberDeviceDraftStore(): DraftStore = remember { DeviceDraftStore() }
