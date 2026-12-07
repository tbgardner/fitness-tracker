package io.github.tbgardner.fitness.backend.profile

import io.github.tbgardner.fitness.backend.api.Operation
import io.github.tbgardner.fitness.backend.api.jsonResponse
import io.github.tbgardner.fitness.shared.api.ProfileDto

/** `getProfile` — GET /profile (DES-001.openapi.yaml): the profile of the [EnsureProfile] step. */
class GetProfile(private val ensureProfile: EnsureProfile) {
    fun operation() = Operation("getProfile", "GET /profile") { request ->
        val profile = ensureProfile(request.caller)
        jsonResponse(
            200,
            ProfileDto.serializer(),
            ProfileDto(profile.userId, profile.email, profile.privacyNoticeVersion, profile.privacyAcceptedAt),
        )
    }
}
