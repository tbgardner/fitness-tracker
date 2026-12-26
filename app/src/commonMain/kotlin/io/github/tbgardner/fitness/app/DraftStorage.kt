package io.github.tbgardner.fitness.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import io.github.tbgardner.fitness.shared.draft.DraftStore
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore

/**
 * The platform's draft store of D-5 (PLAN-005/TASK-4): Android no-backup folder, iOS Application Support, web localStorage.
 * Each platform builds it its own way (Android needs the app's `Context`), so it is created here.
 */
@Composable
internal expect fun rememberDeviceDraftStore(): DraftStore

/** The draft store of the app. No screen reads it yet; the workout keeper of ARCH-005 §3.1 will. */
internal val LocalDraftStore = compositionLocalOf<DraftStore> { InMemoryDraftStore() }
