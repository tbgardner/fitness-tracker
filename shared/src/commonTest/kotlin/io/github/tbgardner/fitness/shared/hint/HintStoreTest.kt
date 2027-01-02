package io.github.tbgardner.fitness.shared.hint

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private class TextHintDocument : HintDocument {
    var text: String? = null
    var failReads = false
    var failWrites = false
    var writes = 0

    override fun read(): String? {
        check(!failReads)
        return text
    }

    override fun write(text: String) {
        check(!failWrites)
        writes++
        this.text = text
    }
}

/** ARCH-010 §3.1, D-7, AP-1: the hint store's rules, for the in-memory store and the document store alike. */
class HintStoreTest {
    private val document = TextHintDocument()
    private val stores = listOf<() -> HintStore>({ InMemoryHintStore() }, { DocumentHintStore(document) })

    @Test
    fun startsEmptyAndKeepsWhatWasAdded() = runTest {
        for (make in stores) {
            val store = make()
            assertEquals(emptySet(), store.read())
            store.add(Hint.Drop)
            store.add(Hint.Swipe)
            assertEquals(setOf(Hint.Drop, Hint.Swipe), store.read())
        }
    }

    @Test
    fun addingANameTwiceChangesNothing() = runTest {
        for (make in stores) {
            val store = make()
            store.add(Hint.AddSet)
            val text = document.text
            val writes = document.writes
            store.add(Hint.AddSet)
            assertEquals(setOf(Hint.AddSet), store.read())
            if (store is DocumentHintStore) {
                assertEquals(text, document.text)
                assertEquals(writes, document.writes)
            }
        }
    }

    @Test
    fun theDocumentHasFormatAndNames() = runTest {
        DocumentHintStore(document).add(Hint.Drop)
        assertEquals("""{"format":1,"shown":["drop"]}""", document.text)
    }

    @Test
    fun theHintsAreKeptAfterANewStoreOverTheSameDocument() = runTest {
        DocumentHintStore(document).add(Hint.NextField)
        assertEquals(setOf(Hint.NextField), DocumentHintStore(document).read())
    }

    @Test
    fun aDocumentThatCantBeReadCountsAsEmpty() = runTest {
        val unreadable =
            listOf("not json", """{"format":2,"shown":["drop"]}""", """{"shown":["drop"]}""", """{"format":1,"shown":[1]}""", "")
        for (text in unreadable) {
            document.text = text
            val store = DocumentHintStore(document)
            assertEquals(emptySet(), store.read(), text)
            store.add(Hint.Drop)
            assertEquals(setOf(Hint.Drop), store.read(), text)
        }
    }

    @Test
    fun aDocumentThatThrowsOnReadCountsAsEmpty() = runTest {
        document.text = """{"format":1,"shown":["drop"]}"""
        document.failReads = true
        assertEquals(emptySet(), DocumentHintStore(document).read())
    }

    @Test
    fun unknownNamesAreIgnoredOnReadAndKept() = runTest {
        document.text = """{"format":1,"shown":["future","drop"],"extra":true}"""
        val store = DocumentHintStore(document)
        assertEquals(setOf(Hint.Drop), store.read())
        store.add(Hint.Swipe)
        assertTrue("future" in document.text!!)
        assertEquals(setOf(Hint.Drop, Hint.Swipe), store.read())
    }

    @Test
    fun aWriteThatFailsDoesNotThrow() = runTest {
        document.failWrites = true
        val store = DocumentHintStore(document)
        store.add(Hint.Drop)
        assertEquals(emptySet(), store.read())
    }

    @Test
    fun allShownStartsWithEveryHint() = runTest {
        assertEquals(Hint.entries.toSet(), InMemoryHintStore.allShown().read())
    }
}
