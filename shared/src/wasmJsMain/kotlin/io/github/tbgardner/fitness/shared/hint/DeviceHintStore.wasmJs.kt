@file:OptIn(ExperimentalWasmJsInterop::class)

package io.github.tbgardner.fitness.shared.hint

import io.github.tbgardner.fitness.shared.draft.BrowserLocalStorage
import io.github.tbgardner.fitness.shared.draft.LocalStore

/** The hints in `localStorage` under `fiare.hints`. */
actual class DeviceHintStore internal constructor(private val store: HintStore) : HintStore by store {
    constructor() : this(DocumentHintStore(LocalStorageHintDocument(BrowserLocalStorage)))
}

/**
 * The document in [local]. When `localStorage` is full or switched off the text stays in memory, so that hints still show once
 * per run: a write that fails is kept here instead of throwing.
 */
internal class LocalStorageHintDocument(private val local: LocalStore) : HintDocument {
    private var memory: String? = null

    override fun read(): String? = memory ?: try {
        local.get(KEY)
    } catch (e: Throwable) {
        // Switched off: a JavaScript error is a Throwable, not an Exception, in Kotlin/Wasm.
        null
    }

    override fun write(text: String) {
        memory = text
        try {
            local.set(KEY, text)
            memory = null
        } catch (e: Throwable) {
            // Kept in memory only.
        }
    }

    private companion object {
        const val KEY = "fiare.hints"
    }
}
