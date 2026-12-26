package io.github.tbgardner.fitness.backend.deletion

/** A user's stored data: every item of the user's partition (DES-001 §5.2). */
interface UserData {
    fun deleteProfile(userId: String)

    /** Deletes every item the user still has, as read by a consistent read. */
    fun deleteAll(userId: String)
}

/** Removes an account from the user pool; nothing happens if there is none. */
fun interface AccountRemover {
    fun delete(username: String)
}

/**
 * Counts the deletion of a stand-in user as one more billed unit of the month (ARCH-004 AP-7, D-8). Only the dev deletion function
 * has one; it does nothing for any other account.
 */
fun interface DeletionUsageRecorder {
    fun record(deletion: AccountDeletion)
}

/** Deletes Apple's refresh token item of an account (ARCH-004 D-6, AP-8); one that is gone is not an error. */
fun interface AppleTokenRemover {
    fun delete(appleUserId: String)
}

/**
 * The work of the deletion function (DES-001 AP-8, §9 "Deleted accounts"). The order matters. The profile item goes first: from
 * then on every write fails its profile check, so what the sweep finds is all there is. The account goes last: until then a run
 * that failed can be repeated, and every step can be. In dev, the deletion of a stand-in user is counted first (AP-7).
 */
class DeleteAccount private constructor(
    private val data: UserData,
    private val accounts: AccountRemover,
    private val usage: DeletionUsageRecorder?,
    private val tokens: AppleTokenRemover?,
) {
    constructor(data: UserData, accounts: AccountRemover) : this(data, accounts, null, null)

    /** With [usage], which counts the deletion of a stand-in user first (dev only, AP-7). */
    constructor(data: UserData, usage: DeletionUsageRecorder?, accounts: AccountRemover) : this(data, accounts, usage, null)

    /** With [tokens] too: Apple's token item goes with the account, and a run that fails is repeated (ARCH-004 D-6). */
    constructor(data: UserData, usage: DeletionUsageRecorder?, tokens: AppleTokenRemover?, accounts: AccountRemover) :
        this(data, accounts, usage, tokens)

    operator fun invoke(deletion: AccountDeletion) {
        // Before anything is removed and as one idempotent put, so a run that failed and is repeated still counts the unit once.
        usage?.record(deletion)
        // The API function already tried; this is the one that is retried. Idempotent.
        deletion.appleUserId?.let { tokens?.delete(it) }
        data.deleteProfile(deletion.userId)
        data.deleteAll(deletion.userId)
        accounts.delete(deletion.username)
    }
}
