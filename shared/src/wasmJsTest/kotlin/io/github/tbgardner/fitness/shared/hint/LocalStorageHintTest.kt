@file:OptIn(ExperimentalWasmJsInterop::class)

package io.github.tbgardner.fitness.shared.hint

import io.github.tbgardner.fitness.shared.draft.LocalStore
import kotlinx.coroutines.test.runTest
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private fun throwJsError(): Nothing = js("(function(){ throw new Error('off'); })()")

/** ARCH-010 §3.1, D-7: on the web the hints are kept in localStorage, and a full or switched-off one does not throw. */
class LocalStorageHintTest {
    private val entries = mutableMapOf<String, String>()
    private var off = false
    private val local =
        object : LocalStore {
            override fun get(key: String): String? {
                if (off) throwJsError()
                return entries[key]
            }

            override fun set(key: String, value: String) {
                if (off) throwJsError()
                entries[key] = value
            }

            override fun remove(key: String) {
                if (off) throwJsError()
                entries.remove(key)
            }
        }

    @Test
    fun theDocumentIsKeptUnderOneKey() = runTest {
        DocumentHintStore(LocalStorageHintDocument(local)).add(Hint.Drop)
        assertEquals(setOf("fiare.hints"), entries.keys)
        assertEquals(setOf(Hint.Drop), DocumentHintStore(LocalStorageHintDocument(local)).read())
    }

    @Test
    fun aSwitchedOffStorageKeepsTheHintsInMemoryAndDoesNotThrow() = runTest {
        off = true
        val store = DocumentHintStore(LocalStorageHintDocument(local))
        assertEquals(emptySet(), store.read())
        store.add(Hint.Swipe)
        assertEquals(setOf(Hint.Swipe), store.read())
        assertTrue(entries.isEmpty())
    }
}
