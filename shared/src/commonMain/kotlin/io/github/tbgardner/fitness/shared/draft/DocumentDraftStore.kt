package io.github.tbgardner.fitness.shared.draft

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** One document of text per user id, in the platform's app-private place. Any of its functions may throw. */
internal interface DraftDocuments {
    fun read(userId: String): String?

    fun write(userId: String, text: String)

    fun delete(userId: String)
}

internal const val DRAFT_FORMAT = 1

@Serializable
private class DraftDocument(val format: Int, val drafts: List<WorkoutDraft>)

/**
 * The store of D-5 over [DraftDocuments]: one JSON document per user. A document with an unknown `format`, or that can't be
 * read, counts as nothing and is removed. A write or a removal that fails is not an error for the caller.
 */
internal class DocumentDraftStore(private val documents: DraftDocuments) : DraftStore {
    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun read(userId: String): UserDrafts = lock.withLock { load(userId) }

    override suspend fun write(userId: String, draft: WorkoutDraft) = lock.withLock { save(userId, load(userId).with(draft)) }

    override suspend fun remove(userId: String, kind: DraftKind) = lock.withLock { save(userId, load(userId).without(kind)) }

    override suspend fun clear(userId: String) = lock.withLock { attempt { documents.delete(userId) } }

    private fun load(userId: String): UserDrafts {
        val text = try {
            documents.read(userId)
        } catch (e: Exception) {
            null.also { attempt { documents.delete(userId) } }
        }
        text ?: return UserDrafts()
        val drafts =
            try {
                val element = json.parseToJsonElement(text)
                if (element.jsonObject["format"]?.jsonPrimitive?.int != DRAFT_FORMAT) {
                    null
                } else {
                    json.decodeFromJsonElement(DraftDocument.serializer(), element).drafts
                }
            } catch (e: Exception) {
                null
            }
        if (drafts == null) {
            attempt { documents.delete(userId) }
            return UserDrafts()
        }
        return drafts.fold(UserDrafts()) { all, draft -> all.with(draft) }
    }

    private fun save(userId: String, drafts: UserDrafts) = attempt {
        val kept = listOfNotNull(drafts.new, drafts.edit)
        if (kept.isEmpty()) {
            documents.delete(userId)
        } else {
            documents.write(userId, json.encodeToString(DraftDocument.serializer(), DraftDocument(DRAFT_FORMAT, kept)))
        }
    }

    // A failing store is not the caller's problem, and its error text could carry the document: it is dropped.
    private inline fun attempt(action: () -> Unit) {
        try {
            action()
        } catch (e: Exception) {
            // Nothing to do: the draft is kept in memory by the keeper.
        }
    }
}

/** A file name for [userId] that is safe on every file system: letters, digits and `-` as they are, anything else in hex. */
internal fun draftFileName(userId: String): String {
    val safe = userId.isNotEmpty() && userId.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' }
    val name = if (safe) {
        userId
    } else {
        "x" +
            userId.encodeToByteArray().joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    }
    return "drafts-$name.json"
}
