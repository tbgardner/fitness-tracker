package io.github.tbgardner.fitness.backend.profile

import io.github.tbgardner.fitness.backend.api.ApiError
import io.github.tbgardner.fitness.backend.api.Caller
import io.github.tbgardner.fitness.backend.api.Operation
import io.github.tbgardner.fitness.backend.api.jsonResponse
import io.github.tbgardner.fitness.shared.api.ProfileDto
import io.github.tbgardner.fitness.shared.model.Profile
import kotlin.time.Clock
import kotlin.time.Instant

/** What the user pool knows about an account. [createdAt] is the time of the sign-up. */
data class Account(val email: String?, val privacyNoticeVersion: String?, val createdAt: Instant)

fun interface AccountDirectory {
    /** The account named [username], or null if the user pool has none. */
    fun find(username: String): Account?
}

interface ProfileStore {
    /** The profile of [userId] (DES-001 AP-9), or null if none is stored yet. */
    fun find(userId: String): Profile?

    /** Stores [profile] unless its user already has one; false in that case, and nothing is changed. */
    fun create(profile: Profile): Boolean
}

/**
 * `getProfile` — GET /profile (DES-001.openapi.yaml). The profile item is created on the first call: only a verified account can
 * sign in, so that is the first call after verification (DES-001 §5.1). Its email and privacy-notice version come from the
 * account in the user pool; the notice was accepted at sign-up (DES-001 §3.1 signUp), when the account was created.
 */
class GetProfile(private val profiles: ProfileStore, private val accounts: AccountDirectory, private val clock: Clock = Clock.System) {
    fun operation() = Operation("getProfile", "GET /profile") { caller ->
        val profile = profileOf(caller)
        jsonResponse(
            200,
            ProfileDto.serializer(),
            ProfileDto(profile.userId, profile.email, profile.privacyNoticeVersion, profile.privacyAcceptedAt),
        )
    }

    private fun profileOf(caller: Caller): Profile {
        profiles.find(caller.userId)?.let { return it }
        // The token outlived its account: nothing is created for a user that no longer exists.
        val account = accounts.find(caller.username) ?: throw ApiError.unauthorized()
        val profile =
            Profile(
                userId = caller.userId,
                email = checkNotNull(account.email) { "the account has no email" },
                privacyNoticeVersion = checkNotNull(account.privacyNoticeVersion) { "the account has no privacy-notice version" },
                privacyAcceptedAt = account.createdAt,
                createdAt = clock.now(),
            )
        if (profiles.create(profile)) return profile
        // Another first call stored the profile in the meantime: that one is the profile.
        return checkNotNull(profiles.find(caller.userId)) { "the profile exists but can't be read" }
    }
}
