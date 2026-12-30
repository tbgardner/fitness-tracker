@file:OptIn(ExperimentalWasmJsInterop::class)

package io.github.tbgardner.fitness.shared.rest

import io.github.tbgardner.fitness.shared.draft.BrowserLocalStorage
import io.github.tbgardner.fitness.shared.draft.LocalStore

/** The timer data in `localStorage` under `fiare.timer.<name>`: `user.<user id>`, and `device` for the flag. */
actual class DeviceTimerStore internal constructor(private val store: TimerStore) : TimerStore by store {
    constructor() : this(DocumentTimerStore(LocalStorageTimerDocuments(BrowserLocalStorage)))
}

/**
 * The documents in [local]. When `localStorage` is full or switched off the data stays in memory, so that the rest timer works as
 * before: a write that fails is kept here instead of throwing.
 */
internal class LocalStorageTimerDocuments(private val local: LocalStore) : TimerDocuments {
    private val memory = mutableMapOf<String, String>()

    private fun key(name: String) = "fiare.timer.$name"

    override fun read(name: String): String? = memory[name] ?: try {
        local.get(key(name))
    } catch (e: Throwable) {
        // Switched off: a JavaScript error is a Throwable, not an Exception, in Kotlin/Wasm. Nothing is kept.
        null
    }

    override fun write(name: String, text: String) {
        memory[name] = text
        try {
            local.set(key(name), text)
            memory.remove(name)
        } catch (e: Throwable) {
            // Kept in memory only.
        }
    }

    override fun delete(name: String) {
        memory.remove(name)
        try {
            local.remove(key(name))
        } catch (e: Throwable) {
            // Switched off: nothing was written.
        }
    }
}
