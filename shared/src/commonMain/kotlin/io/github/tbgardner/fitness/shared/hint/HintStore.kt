package io.github.tbgardner.fitness.shared.hint

// The hint store of ARCH-010 §3.1, D-7 and AP-1.

/**
 * The hints already shown on this device (ARCH-010 §3.1): one list for all accounts, kept beside the drafts. It never throws for
 * the caller: a document that can't be read counts as empty, and a write that fails is lost. Logging out and deleting the account
 * don't touch it (D-7), so it has no clear.
 */
interface HintStore {
    /** The hints shown so far; empty when there are none or the document can't be read. */
    suspend fun read(): Set<Hint>

    /** Adds [hint]. Adding one that is there changes nothing. */
    suspend fun add(hint: Hint)
}

/** For tests: hints kept in memory. */
class InMemoryHintStore(initial: Set<Hint> = emptySet()) : HintStore {
    private var shown = initial

    override suspend fun read(): Set<Hint> = shown

    override suspend fun add(hint: Hint) {
        shown = shown + hint
    }

    companion object {
        /** A store in which every hint was shown: the starting point of tests that aren't about hints (D-7). */
        fun allShown() = InMemoryHintStore(Hint.entries.toSet())
    }
}
