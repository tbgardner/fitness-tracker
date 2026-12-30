@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.shared.rest

import io.github.tbgardner.fitness.shared.api.RestSettingsDto
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

private class MapTimerDocuments : TimerDocuments {
    val texts = mutableMapOf<String, String>()
    var failReads = false
    var failWrites = false

    override fun read(name: String): String? {
        check(!failReads)
        return texts[name]
    }

    override fun write(name: String, text: String) {
        check(!failWrites)
        texts[name] = text
    }

    override fun delete(name: String) {
        texts.remove(name)
    }
}

/** ARCH-006 §3.1, D-1, D-5: the timer store's rules, for the in-memory store and the document store alike. */
class TimerStoreTest {
    private val documents = MapTimerDocuments()
    private val stores = listOf<() -> TimerStore>({ InMemoryTimerStore() }, { DocumentTimerStore(documents) })

    private val at = Instant.fromEpochMilliseconds(1_700_000_000_000)
    private val timer = UserTimer(
        settings = RestSettingsDto(true, mapOf("squat" to 180), 60, mapOf("squat" to 120)),
        pending = PendingRestChanges(PendingTimer(false, at), mapOf("squat" to PendingRestTime(150, at))),
        rest = Rest("w-1", "squat", "Back Squat", 2, at, at + kotlin.time.Duration.parse("PT2M"), 120),
    )

    @Test
    fun writesAndReadsPerUserId() = runTest {
        for (make in stores) {
            val store = make()
            assertEquals(UserTimer(), store.read("u1"))
            store.write("u1", timer)
            assertEquals(timer, store.read("u1"))
            assertEquals(UserTimer(), store.read("u2"))
            store.write("u1", timer.copy(rest = null))
            assertNull(store.read("u1").rest)
        }
    }

    @Test
    fun aDocumentIsKeptAfterANewStoreOverTheSameDocuments() = runTest {
        DocumentTimerStore(documents).write("u1", timer)
        assertEquals(timer, DocumentTimerStore(documents).read("u1"))
    }

    @Test
    fun clearRemovesTheUsersDataAndKeepsTheDeviceFlag() = runTest {
        for (make in stores) {
            val store = make()
            store.write("u1", timer)
            store.write("u2", timer)
            store.setNotificationsAsked(true)
            store.clear("u1")
            assertEquals(UserTimer(), store.read("u1"))
            assertEquals(timer, store.read("u2"))
            assertTrue(store.notificationsAsked())
        }
    }

    @Test
    fun theDeviceFlagIsOffUntilSet() = runTest {
        for (make in stores) {
            val store = make()
            assertFalse(store.notificationsAsked())
            store.setNotificationsAsked(true)
            assertTrue(store.notificationsAsked())
        }
    }

    @Test
    fun aDocumentThatCantBeReadIsIgnoredAndRemoved() = runTest {
        val unreadable = listOf(
            "not json",
            """{"format":2,"rest":null}""",
            """{"settings":null}""",
            """{"format":1,"rest":{"workoutId":1}}""",
        )
        for (text in unreadable) {
            documents.texts[userDocument("u1")] = text
            documents.texts[DEVICE_DOCUMENT] = text
            val store = DocumentTimerStore(documents)
            assertEquals(UserTimer(), store.read("u1"))
            assertFalse(store.notificationsAsked())
            assertTrue(documents.texts.isEmpty(), text)
        }
    }

    @Test
    fun aDocumentThatThrowsOnReadIsIgnoredAndRemoved() = runTest {
        documents.texts[userDocument("u1")] = "{}"
        documents.failReads = true
        assertEquals(UserTimer(), DocumentTimerStore(documents).read("u1"))
        assertTrue(documents.texts.isEmpty())
    }

    @Test
    fun aWriteThatFailsDoesNotThrow() = runTest {
        documents.failWrites = true
        val store = DocumentTimerStore(documents)
        store.write("u1", timer)
        store.setNotificationsAsked(true)
        assertEquals(UserTimer(), store.read("u1"))
    }

    @Test
    fun fileNamesAreSafeAndDistinct() {
        assertEquals("timer-device.json", timerFileName(DEVICE_DOCUMENT))
        assertTrue(timerFileName(userDocument("a/../b")).all { it.isLetterOrDigit() || it in "-." })
        assertTrue(timerFileName(userDocument("a")) != timerFileName(userDocument("b")))
    }
}
