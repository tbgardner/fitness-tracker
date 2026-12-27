package io.github.tbgardner.fitness.shared.draft

/**
 * The store of drafts (ARCH-005 §3.1, D-5), per user id, in app-private storage. It never throws for the caller: a write that
 * fails is lost without a message, and a document with an unknown format or that can't be read is ignored and removed. Nothing
 * of a draft is logged (ARCH-005 §9).
 */
interface DraftStore {
    /** The kept drafts of [userId]. */
    suspend fun read(userId: String): UserDrafts

    /** Replaces the draft of the same kind as [draft]. */
    suspend fun write(userId: String, draft: WorkoutDraft)

    /** That draft is gone. */
    suspend fun remove(userId: String, kind: DraftKind)

    /** Nothing of [userId] is left on the device. */
    suspend fun clear(userId: String)
}

/** For tests: drafts kept in memory. */
class InMemoryDraftStore : DraftStore {
    private val drafts = mutableMapOf<String, UserDrafts>()

    override suspend fun read(userId: String): UserDrafts = drafts[userId] ?: UserDrafts()

    override suspend fun write(userId: String, draft: WorkoutDraft) {
        drafts[userId] = read(userId).with(draft)
    }

    override suspend fun remove(userId: String, kind: DraftKind) {
        val rest = read(userId).without(kind)
        if (rest == UserDrafts()) drafts.remove(userId) else drafts[userId] = rest
    }

    override suspend fun clear(userId: String) {
        drafts.remove(userId)
    }
}

internal fun UserDrafts.with(draft: WorkoutDraft): UserDrafts = if (draft.kind == DraftKind.NEW) copy(new = draft) else copy(edit = draft)

internal fun UserDrafts.without(kind: DraftKind): UserDrafts = if (kind == DraftKind.NEW) copy(new = null) else copy(edit = null)
