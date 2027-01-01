@file:OptIn(ExperimentalWasmJsInterop::class)

package io.github.tbgardner.fitness.shared.draft

/** The drafts in `localStorage` under `fiare.drafts.<user id>` (D-5): session storage would end with the tab. */
actual class DeviceDraftStore internal constructor(private val store: DraftStore) : DraftStore by store {
    constructor() : this(DocumentDraftStore(LocalStorageDocuments(BrowserLocalStorage)))
}

/** A key-value store of the browser. Any function may throw: `localStorage` is full, or switched off. */
internal interface LocalStore {
    fun get(key: String): String?

    fun set(key: String, value: String)

    fun remove(key: String)
}

/**
 * The documents in [local]. When `localStorage` is full or switched off the draft stays in memory, so that logging and
 * saving work as before (ARCH-005 §10): a write that fails is kept here instead of throwing.
 */
internal class LocalStorageDocuments(private val local: LocalStore) : DraftDocuments {
    private val memory = mutableMapOf<String, String>()

    private fun key(userId: String) = "fiare.drafts.$userId"

    override fun read(userId: String): String? = memory[userId] ?: try {
        local.get(key(userId))
    } catch (e: Throwable) {
        // Switched off: a JavaScript error is a Throwable, not an Exception, in Kotlin/Wasm. Nothing is kept.
        null
    }

    override fun write(userId: String, text: String) {
        memory[userId] = text
        try {
            local.set(key(userId), text)
            memory.remove(userId)
        } catch (e: Throwable) {
            // Kept in memory only.
        }
    }

    override fun delete(userId: String) {
        memory.remove(userId)
        try {
            local.remove(key(userId))
        } catch (e: Throwable) {
            // Switched off: nothing was written.
        }
    }
}

private fun storageGet(key: String): String? = js("globalThis.localStorage.getItem(key)")

private fun storageSet(key: String, value: String): Unit = js("globalThis.localStorage.setItem(key, value)")

private fun storageRemove(key: String): Unit = js("globalThis.localStorage.removeItem(key)")

internal object BrowserLocalStorage : LocalStore {
    override fun get(key: String): String? = storageGet(key)

    override fun set(key: String, value: String) = storageSet(key, value)

    override fun remove(key: String) = storageRemove(key)
}
