package io.github.tbgardner.fitness.backend.profile

import io.github.tbgardner.fitness.backend.api.ApiError
import io.github.tbgardner.fitness.backend.api.Caller
import io.github.tbgardner.fitness.backend.api.Operation
import io.github.tbgardner.fitness.backend.api.jsonResponse
import io.github.tbgardner.fitness.shared.api.AcceptPrivacyNoticeRequestDto
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.ErrorCode
import io.github.tbgardner.fitness.shared.api.ProfileDto
import io.github.tbgardner.fitness.shared.model.Profile
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.time.Clock

private const val INVALID_INPUT_MESSAGE = "Invalid input"
private const val MAX_VERSION_LENGTH = 40
private val RequestJson = Json(from = ApiJson) { ignoreUnknownKeys = true }

/** Sets the privacy-notice version of an account in the user pool (`AdminUpdateUserAttributes`, ARCH-004 AP-2). */
fun interface PrivacyVersionRecorder {
    fun record(username: String, version: String)
}

/**
 * `acceptPrivacyNotice` — PUT /profile/privacy-notice (ARCH-004 D-4, AP-2; CP-004/US-5.AC-3): sets the account's privacy-notice
 * version to the one the user was shown, then creates the profile with `privacyAcceptedAt` = now, then answers the stored profile.
 * Repeating it changes nothing: a stored profile is answered as it is, and an account that already has a version keeps it (the
 * profile is then created as ensure-profile does). An account that does not exist or is disabled is 404, with nothing written.
 * After its conditional put it reads the account again, as [EnsureProfile] does: if the account was disabled in between, the
 * profile is deleted and the answer is 404.
 */
class AcceptPrivacyNotice(
    private val profiles: ProfileStore,
    private val accounts: AccountDirectory,
    private val recorder: PrivacyVersionRecorder,
    private val ensureProfile: EnsureProfile,
    private val clock: Clock = Clock.System,
) {
    fun operation() = Operation("acceptPrivacyNotice", "PUT /profile/privacy-notice") { request ->
        val version = versionOf(request.body)
        val caller = request.caller
        val profile = profiles.find(caller.userId) ?: accept(caller.userId, caller.username, version)
        jsonResponse(
            200,
            ProfileDto.serializer(),
            ProfileDto(profile.userId, profile.email, profile.privacyNoticeVersion, profile.privacyAcceptedAt),
        )
    }

    private fun accept(userId: String, username: String, version: String): Profile {
        val account = accounts.find(username)?.takeIf { it.enabled } ?: throw ApiError.notFound()
        // A version is there already (a password account, or an earlier call that stopped before the profile): it stays.
        if (!account.privacyNoticeVersion.isNullOrEmpty()) return ensureProfile(Caller(userId, username))
        recorder.record(username, version)
        val profile =
            Profile(
                userId = userId,
                email = checkNotNull(account.email) { "the account has no email" },
                privacyNoticeVersion = version,
                privacyAcceptedAt = clock.now(),
                createdAt = clock.now(),
            )
        if (profiles.create(profile)) {
            if (accounts.find(username)?.enabled != true) {
                profiles.delete(userId)
                throw ApiError.notFound()
            }
            return profile
        }
        // Another call stored the profile in the meantime: that one is the profile.
        return checkNotNull(profiles.find(userId)) { "the profile exists but can't be read" }
    }

    private fun versionOf(body: String?): String {
        val version =
            try {
                RequestJson.decodeFromString(AcceptPrivacyNoticeRequestDto.serializer(), body.orEmpty()).privacyNoticeVersion
            } catch (e: SerializationException) {
                throw ApiError(422, ErrorCode.VALIDATION_ERROR, INVALID_INPUT_MESSAGE)
            }
        if (version.isEmpty() || version.length > MAX_VERSION_LENGTH) {
            throw ApiError(422, ErrorCode.VALIDATION_ERROR, INVALID_INPUT_MESSAGE, "$.privacyNoticeVersion")
        }
        return version
    }
}
