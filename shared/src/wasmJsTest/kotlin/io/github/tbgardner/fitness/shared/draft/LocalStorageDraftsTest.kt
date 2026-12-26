package io.github.tbgardner.fitness.shared.draft

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** D-5, ARCH-005 §10: on the web, a full or switched-off localStorage does not throw. */
class LocalStorageDraftsTest {
    private val entries = mutableMapOf<String, String>()
    private var off = false
    private val local =
        object : LocalStore {
            override fun get(key: String): String? = if (off) error("off") else entries[key]

            override fun set(key: String, value: String) {
                check(!off) { "full" }
                entries[key] = value
            }

            override fun remove(key: String) {
                check(!off) { "off" }
                entries.remove(key)
            }
        }
    private val draft = WorkoutDraft(DraftKind.NEW, "w-1", "2026-12-26", "18:30", 1)

    @Test
    fun theDocumentIsKeptUnderTheUsersKey() = runTest {
        val store = DocumentDraftStore(LocalStorageDocuments(local))
        store.write("u1", draft)
        assertEquals(setOf("fiare.drafts.u1"), entries.keys)
        assertEquals(UserDrafts(draft), DocumentDraftStore(LocalStorageDocuments(local)).read("u1"))
        store.clear("u1")
        assertTrue(entries.isEmpty())
    }

    @Test
    fun aFullOrSwitchedOffStorageDoesNotThrowAndTheDraftStaysInMemory() = runTest {
        off = true
        val store = DocumentDraftStore(LocalStorageDocuments(local))
        store.write("u1", draft)
        assertEquals(UserDrafts(draft), store.read("u1"))
        store.remove("u1", DraftKind.NEW)
        store.clear("u1")
        assertEquals(UserDrafts(), store.read("u1"))
    }
}
