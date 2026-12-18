package io.github.tbgardner.fitness.acceptance.account

import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.acceptance.support.create
import io.github.tbgardner.fitness.acceptance.support.customExercises
import io.github.tbgardner.fitness.acceptance.support.expectRejected
import io.github.tbgardner.fitness.shared.api.AccountDeletionRequestDto
import io.github.tbgardner.fitness.shared.api.ErrorCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A token that is still valid after account deletion (SPEC-001/US-3.AC-1; DES-001 §9 "Deleted accounts and tokens that are still valid"). */
class DeletedAccountTokenTest {
    @Test
    fun tc_3_1_2_stillValidTokenAfterAccountDeletionIsRefusedAsNotFound() = apiTest(fresh = true) {
        // Given a user who confirmed account deletion and still holds the access token they had before
        api.requestAccountDeletion(AccountDeletionRequestDto(email))

        // When they request their profile and then create the custom exercise "Sled Push" (Legs) with that token
        val profile = expectRejected(404, "getProfile with the token held before deletion") { api.getProfile() }
        val created = expectRejected(404, "createExercise \"Sled Push\" with the token held before deletion") {
            create("Sled Push", "legs")
        }

        // Then both requests are refused as not found (404)
        assertEquals(ErrorCode.NOT_FOUND, profile.error?.code, "getProfile's error code")
        assertEquals(ErrorCode.NOT_FOUND, created.error?.code, "createExercise's error code")

        // And the exercise can't be retrieved afterwards
        val custom = runCatching { customExercises() }
        custom.exceptionOrNull()?.let { e ->
            // A refused read is also "not retrievable", but only as not found.
            assertEquals(404, (e as? io.github.tbgardner.fitness.shared.api.ApiException)?.status, "listExercises' failure: $e")
        }
        custom.getOrNull()?.let { list ->
            assertTrue(list.none { it.name == "Sled Push" }, "\"Sled Push\" is retrievable: $list")
        }
    }
}
