package io.github.tbgardner.fitness.backend.profile

import io.github.tbgardner.fitness.backend.api.ApiError
import io.github.tbgardner.fitness.backend.api.Caller
import io.github.tbgardner.fitness.shared.model.Profile
import kotlin.time.Clock
import kotlin.time.Instant

/** What the user pool knows about an account. [createdAt] is the time of the sign-up. */
data class Account(val enabled: Boolean, val email: String?, val privacyNoticeVersion: String?, val createdAt: Instant)

fun interface AccountDirectory {
    /** The account named [username], or null if the user pool has none. */
    fun find(username: String): Account?
}

interface ProfileStore {
    /** The profile of [userId] (DES-001 AP-9), or null if none is stored yet. */
    fun find(userId: String): Profile?

    /** Stores [profile] unless its user already has one; false in that case, and nothing is changed. */
    fun create(profile: Profile): Boolean

    /** Deletes the profile of [userId], if there is one. */
    fun delete(userId: String)
}

/**
 * The ensure-profile step (DES-001 §5.1, §9 "Deleted accounts"), for getProfile and for the writes: the caller's profile, created
 * if there is none yet. It is created only for an account that exists and is enabled, so a token that is still valid after account
 * deletion started stores nothing and gets 404. Its email and privacy-notice version come from the account; the notice was
 * accepted at sign-up, when the account was created. After its conditional put it reads the account again: if the account was
 * disabled in between, the profile it created is deleted and the answer is 404, with nothing written (REV-TASK-32-r1 F-3). The
 * profile then exists before the account is disabled, so the deletion function's sweep deletes it.
 */
class EnsureProfile(private val profiles: ProfileStore, private val accounts: AccountDirectory, private val clock: Clock = Clock.System) {
    operator fun invoke(caller: Caller): Profile {
        profiles.find(caller.userId)?.let { return it }
        val account = accounts.find(caller.username)?.takeIf { it.enabled } ?: throw ApiError.notFound()
        val profile =
            Profile(
                userId = caller.userId,
                email = checkNotNull(account.email) { "the account has no email" },
                privacyNoticeVersion = checkNotNull(account.privacyNoticeVersion) { "the account has no privacy-notice version" },
                privacyAcceptedAt = account.createdAt,
                createdAt = clock.now(),
            )
        if (profiles.create(profile)) {
            if (accounts.find(caller.username)?.enabled != true) {
                profiles.delete(caller.userId)
                throw ApiError.notFound()
            }
            return profile
        }
        // Another first call stored the profile in the meantime: that one is the profile.
        return checkNotNull(profiles.find(caller.userId)) { "the profile exists but can't be read" }
    }
}
