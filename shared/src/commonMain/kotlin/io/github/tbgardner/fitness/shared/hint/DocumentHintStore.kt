package io.github.tbgardner.fitness.shared.hint

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The one document of text of the hint store, in the platform's app-private place. Any of its functions may throw. */
internal interface HintDocument {
    fun read(): String?

    fun write(text: String)
}

internal const val HINT_FORMAT = 1

@Serializable
private class HintsDocument(val format: Int, val shown: List<String> = emptyList())

/**
 * The store of ARCH-010 §3.1 over a [HintDocument]: JSON with `format` (1) and the names shown. A document that can't be read, or
 * has another format, counts as empty and is replaced by the next write. Names this version doesn't know are kept, not dropped.
 */
internal class DocumentHintStore(private val document: HintDocument) : HintStore {
    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun read(): Set<Hint> = lock.withLock { names().mapNotNull(Hint::fromKey).toSet() }

    override suspend fun add(hint: Hint) = lock.withLock {
        val names = names()
        if (hint.key in names) return@withLock
        try {
            document.write(json.encodeToString(HintsDocument.serializer(), HintsDocument(HINT_FORMAT, names + hint.key)))
        } catch (e: Throwable) {
            // A failing store is not the caller's problem, and its error text could carry the document: it is dropped.
        }
    }

    private fun names(): List<String> = try {
        val text = document.read() ?: return emptyList()
        json.decodeFromString(HintsDocument.serializer(), text).takeIf { it.format == HINT_FORMAT }?.shown?.distinct() ?: emptyList()
    } catch (e: Throwable) {
        emptyList()
    }
}
