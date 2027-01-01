@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.shared.rest

import io.github.tbgardner.fitness.shared.api.RestSettingsDto
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** One document of text per name, in the platform's app-private place. Any of its functions may throw. */
internal interface TimerDocuments {
    fun read(name: String): String?

    fun write(name: String, text: String)

    fun delete(name: String)
}

internal const val TIMER_FORMAT = 1

/** The document name of an account's timer data, and of the device's flag. */
internal fun userDocument(userId: String) = "user.$userId"

internal const val DEVICE_DOCUMENT = "device"

@Serializable
private class RestDocument(
    val workoutId: String,
    val exerciseId: String,
    val exerciseName: String,
    val setNumber: Int,
    val startedAt: Long,
    val endsAt: Long,
    val lengthSeconds: Int,
)

@Serializable
private class TimerDocument(
    val format: Int,
    val settings: RestSettingsDto? = null,
    val pending: PendingRestChanges = PendingRestChanges(),
    val rest: RestDocument? = null,
)

@Serializable
private class DeviceDocument(val format: Int, val notificationsAsked: Boolean)

/**
 * The store of ARCH-006 §3.1 over [TimerDocuments]: one JSON document per user, and one for the device flag. A document with an
 * unknown `format`, or that can't be read, counts as nothing and is removed. A write or a removal that fails is not an error for
 * the caller.
 */
internal class DocumentTimerStore(private val documents: TimerDocuments) : TimerStore {
    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun read(userId: String): UserTimer = lock.withLock {
        val document = load(userDocument(userId), TimerDocument.serializer()) { it.format } ?: return@withLock UserTimer()
        UserTimer(document.settings, document.pending, document.rest?.toRest())
    }

    override suspend fun write(userId: String, timer: UserTimer) = lock.withLock {
        attempt {
            if (timer == UserTimer()) {
                documents.delete(userDocument(userId))
            } else {
                val document = TimerDocument(TIMER_FORMAT, timer.settings, timer.pending, timer.rest?.toDocument())
                documents.write(userDocument(userId), json.encodeToString(TimerDocument.serializer(), document))
            }
        }
    }

    override suspend fun clear(userId: String) = lock.withLock { attempt { documents.delete(userDocument(userId)) } }

    override suspend fun notificationsAsked(): Boolean = lock.withLock {
        load(DEVICE_DOCUMENT, DeviceDocument.serializer()) { it.format }?.notificationsAsked ?: false
    }

    override suspend fun setNotificationsAsked(asked: Boolean) = lock.withLock {
        attempt {
            val text = json.encodeToString(DeviceDocument.serializer(), DeviceDocument(TIMER_FORMAT, asked))
            documents.write(DEVICE_DOCUMENT, text)
        }
    }

    private fun <T> load(name: String, serializer: KSerializer<T>, format: (T) -> Int): T? {
        val text =
            try {
                documents.read(name)
            } catch (e: Throwable) {
                attempt { documents.delete(name) }
                return null
            } ?: return null
        val document =
            try {
                val element = json.parseToJsonElement(text)
                if (element.jsonObject["format"]?.jsonPrimitive?.int != TIMER_FORMAT) {
                    null
                } else {
                    json.decodeFromJsonElement(serializer, element).takeIf { format(it) == TIMER_FORMAT }
                }
            } catch (e: Throwable) {
                null
            }
        if (document == null) attempt { documents.delete(name) }
        return document
    }

    // A failing store is not the caller's problem, and its error text could carry the document: it is dropped.
    private inline fun attempt(action: () -> Unit) {
        try {
            action()
        } catch (e: Throwable) {
            // Nothing to do: the keeper holds the data in memory.
        }
    }
}

private fun Rest.toDocument() = RestDocument(
    workoutId,
    exerciseId,
    exerciseName,
    setNumber,
    startedAt.toEpochMilliseconds(),
    endsAt.toEpochMilliseconds(),
    lengthSeconds,
)

private fun RestDocument.toRest() = Rest(
    workoutId,
    exerciseId,
    exerciseName,
    setNumber,
    Instant.fromEpochMilliseconds(startedAt),
    Instant.fromEpochMilliseconds(endsAt),
    lengthSeconds,
)

/** A file name for [name] that is safe on every file system: letters, digits and `-` as they are, anything else in hex. */
internal fun timerFileName(name: String): String {
    val safe = name.isNotEmpty() && name.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' }
    val text = if (safe) name else "x" + name.encodeToByteArray().joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    return "timer-$text.json"
}
