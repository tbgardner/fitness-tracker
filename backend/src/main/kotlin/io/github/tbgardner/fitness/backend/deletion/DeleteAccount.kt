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
 * The work of the deletion function (DES-001 AP-8, §9 "Deleted accounts"). The order matters. The profile item goes first: from
 * then on every write fails its profile check, so what the sweep finds is all there is. The account goes last: until then a run
 * that failed can be repeated, and every step can be.
 */
class DeleteAccount(private val data: UserData, private val accounts: AccountRemover) {
    operator fun invoke(deletion: AccountDeletion) {
        data.deleteProfile(deletion.userId)
        data.deleteAll(deletion.userId)
        accounts.delete(deletion.username)
    }
}
