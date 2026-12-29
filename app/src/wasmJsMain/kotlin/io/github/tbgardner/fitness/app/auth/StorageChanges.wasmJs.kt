@file:OptIn(ExperimentalWasmJsInterop::class)

package io.github.tbgardner.fitness.app.auth

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

private fun listenToStorage(callback: () -> Unit): Unit = js("globalThis.addEventListener('storage', function () { callback() })")

private fun listenToVisibility(callback: () -> Unit): Unit =
    js("globalThis.document.addEventListener('visibilitychange', function () { if (!globalThis.document.hidden) callback() })")

/** The page loads itself again: another user's login is there (ARCH-007 D-4, CP-007/BR-3). */
internal fun reloadPage(): Unit = js("globalThis.location.reload()")

/**
 * Emits when another tab may have changed the remembered login: on the browser's storage event, and when this tab becomes visible,
 * because a sleeping tab may have missed the event (ARCH-007 D-4). The listeners are added once and live as long as the page.
 */
internal fun storageChanges(): Flow<Unit> {
    val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    listenToStorage { changes.tryEmit(Unit) }
    listenToVisibility { changes.tryEmit(Unit) }
    return changes
}
