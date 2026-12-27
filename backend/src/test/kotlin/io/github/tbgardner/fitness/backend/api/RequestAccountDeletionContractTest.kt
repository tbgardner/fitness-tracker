package io.github.tbgardner.fitness.backend.api

import com.fasterxml.jackson.databind.JsonNode
import io.github.tbgardner.fitness.backend.deletion.AccountDeletion
import io.github.tbgardner.fitness.backend.deletion.AccountDisabler
import io.github.tbgardner.fitness.backend.deletion.AppleAccessEnding
import io.github.tbgardner.fitness.backend.deletion.DeletionStarter
import io.github.tbgardner.fitness.backend.deletion.RequestAccountDeletion
import io.github.tbgardner.fitness.backend.federation.StoredAppleTokens
import io.github.tbgardner.fitness.backend.profile.Account
import io.github.tbgardner.fitness.shared.api.AccountDeletionRequestDto
import io.github.tbgardner.fitness.shared.api.ApiJson
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val ROUTE = "POST /profile/deletion"

// PLAN-001/TASK-32, moved to the merged contract by PLAN-004/TASK-17 (ARCH-004 D-5): the contract test of requestAccountDeletion:
// its route, its declared statuses, their schemas and error codes, and what happens to the account before the 202 answer.
class RequestAccountDeletionContractTest {
    private val document: JsonNode = mergedOpenApiDocument()
    private val operation: JsonNode = document.path("paths").path("/profile/deletion").path("post")

    /** What was done to the account, in order. */
    private val calls = mutableListOf<String>()
    private val disabler = AccountDisabler { calls += "disable $it" }
    private val starter = DeletionStarter { calls += "start ${it.userId} ${it.username}" }

    private fun body(confirmation: String) = ApiJson.encodeToString(AccountDeletionRequestDto(confirmation))

    private fun ApiHandler.delete(body: String?) = call(event(routeKey = ROUTE, body = body))

    @Test
    fun theWordDeleteIsAcceptedWith202AfterTheAccountIsDisabledAndTheDeletionStarted() {
        assertEquals("requestAccountDeletion", operation.path("operationId").asText())

        val answer = handler(disabler = disabler, starter = starter).delete(body("DELETE"))

        assertEquals(202, answer.status)
        document.assertMatchesResponse(operation, "202", answer)
        // Not an Apple account (no AppleAccessEnding): there is no access to end, so the answer is true (ARCH-004 openapi).
        assertEquals("""{"appleAccessRemoved":true}""", answer.body)
        assertEquals(listOf("disable $USER_ID", "start $USER_ID $USER_ID"), calls)
        assertTrue(""""operation":"requestAccountDeletion"""" in answer.log)
        assertTrue(EMAIL !in answer.log)
    }

    /** An Apple account: Apple's id, the stored token and Apple's answer are faked; [calls] shows the order. */
    private fun appleEnding(removed: Boolean, token: String? = "r.token", failIdentities: Boolean = false) = AppleAccessEnding(
        identities = { if (failIdentities) error("unavailable") else "001.apple" },
        tokens = object : StoredAppleTokens {
            override fun get(appleUserId: String) = token

            override fun delete(appleUserId: String) {
                calls += "delete token $appleUserId"
            }
        },
        revoker = { id, t ->
            calls += "revoke $id ${t != null}"
            removed
        },
        log = {},
    )

    private fun apple(ending: AppleAccessEnding) = RequestAccountDeletion(disabler, starter, apple = ending).operation().handle(
        ApiRequest(Caller(USER_ID, USER_ID), body("DELETE"), emptyMap(), emptyMap()),
    )

    // CP-004/US-6.AC-3, TC-6.3.2: Apple ends Fiare's access and the token item goes, before the account is disabled.
    @Test
    fun anAppleAccountWhoseAccessAppleEndedIsAnsweredTrueAndTheTokenIsDeletedBeforeTheAccountIsDisabled() {
        val answer = apple(appleEnding(removed = true))

        assertEquals(202, answer.status)
        assertEquals("""{"appleAccessRemoved":true}""", answer.body)
        assertEquals(listOf("revoke 001.apple true", "delete token 001.apple", "disable $USER_ID", "start $USER_ID $USER_ID"), calls)
    }

    // CP-004/US-6.AC-5, TC-6.5.1: Apple does not accept; the account is deleted anyway and the app is told.
    @Test
    fun anAppleAccountWhoseAccessAppleDidNotEndIsDeletedAnywayAndAnsweredFalse() {
        val answer = apple(appleEnding(removed = false))

        assertEquals(202, answer.status)
        assertEquals("""{"appleAccessRemoved":false}""", answer.body)
        assertEquals(listOf("revoke 001.apple true", "delete token 001.apple", "disable $USER_ID", "start $USER_ID $USER_ID"), calls)
    }

    @Test
    fun anAppleAccountWithNoStoredTokenIsDeletedAnywayAndAnsweredFalse() {
        val answer = apple(appleEnding(removed = true, token = null))

        assertEquals("""{"appleAccessRemoved":false}""", answer.body)
        assertEquals(listOf("delete token 001.apple", "disable $USER_ID", "start $USER_ID $USER_ID"), calls)
    }

    @Test
    fun anAccountWhoseAppleIdentityCouldNotBeReadIsDeletedAnywayAndAnsweredFalse() {
        val answer = apple(appleEnding(removed = true, failIdentities = true))

        assertEquals("""{"appleAccessRemoved":false}""", answer.body)
        assertEquals(listOf("disable $USER_ID", "start $USER_ID $USER_ID"), calls)
    }

    @Test
    fun theWordIsAcceptedInAnyCapitalisation() {
        for (typed in listOf("delete", "Delete", "dElEtE")) {
            calls.clear()

            val answer = handler(disabler = disabler, starter = starter).delete(body(typed))

            assertEquals(202, answer.status, typed)
            assertEquals(2, calls.size, typed)
        }
    }

    @Test
    fun anythingElseIsConfirmationMismatchAndNothingHappens() {
        for (typed in listOf("DELET", "DELETED", "", " DELETE", "DELETE ", EMAIL, "other@example.com")) {
            val answer = handler(disabler = disabler, starter = starter).delete(body(typed))

            assertEquals(422, answer.status, typed)
            document.assertMatchesResponse(operation, "422", answer)
            assertTrue(""""code":"CONFIRMATION_MISMATCH"""" in answer.body, answer.body)
            assertTrue(EMAIL !in answer.body && EMAIL !in answer.log)
        }
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun aBodyThatIsNotAnAccountDeletionRequestIsAValidationError() {
        for (body in listOf(null, "", "{", "[]", "{}", """{"confirmation":null}""", """{"confirmation":5}""")) {
            val answer = handler(disabler = disabler, starter = starter).delete(body)

            assertEquals(422, answer.status, "body $body")
            document.assertMatchesResponse(operation, "422", answer)
            assertTrue(""""code":"VALIDATION_ERROR"""" in answer.body, answer.body)
        }
        assertEquals(emptyList<String>(), calls)
    }

    /** ARCH-004 D-5: the old body is refused, not read as a second way to confirm (a test, not a case). */
    @Test
    fun theOldConfirmEmailBodyIsAValidationError() {
        for (body in listOf("""{"confirmEmail":"$EMAIL"}""", """{"confirmEmail":"DELETE"}""")) {
            val answer = handler(disabler = disabler, starter = starter).delete(body)

            assertEquals(422, answer.status, body)
            document.assertMatchesResponse(operation, "422", answer)
            assertTrue(""""code":"VALIDATION_ERROR"""" in answer.body, answer.body)
        }
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun otherPropertiesAreIgnored() {
        val answer = handler(disabler = disabler, starter = starter).delete("""{"confirmation":"DELETE","other":1}""")

        assertEquals(202, answer.status)
    }

    @Test
    fun anAccountThatIsAlreadyDisabledCanBeDeletedAgain() {
        val accounts = FakeAccounts(mutableMapOf(USER_ID to Account(false, EMAIL, "2026-11-01", SIGNED_UP_AT)))

        val answer = handler(accounts = accounts, disabler = disabler, starter = starter).delete(body("DELETE"))

        assertEquals(202, answer.status)
        assertEquals(listOf("disable $USER_ID", "start $USER_ID $USER_ID"), calls)
    }

    @Test
    fun nothingIsStartedForAnAccountThatCouldNotBeDisabled() {
        val answer = handler(disabler = { error("unavailable") }, starter = starter).delete(body("DELETE"))

        assertEquals(500, answer.status)
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun aDeletionThatCouldNotBeStartedIsNotAccepted() {
        val answer = handler(disabler = disabler, starter = { error("unavailable") }).delete(body("DELETE"))

        assertEquals(500, answer.status)
    }

    @Test
    fun aDeletionThatCouldNotBeStartedLogsTheMetricWithTheUserIdAndUsernameButNoEmail() {
        val lines = mutableListOf<String>()
        val request = RequestAccountDeletion(disabler, { error("unavailable") }, { lines += it })

        val failure = runCatching {
            request.operation().handle(ApiRequest(Caller(USER_ID, USER_ID), body("DELETE"), emptyMap(), emptyMap()))
        }.exceptionOrNull()

        assertTrue(failure is IllegalStateException)
        val line = Json.parseToJsonElement(lines.single()).jsonObject
        assertEquals(1, line.getValue("AccountDeletionStartFailed").jsonPrimitive.int)
        assertEquals(USER_ID, line.getValue("userId").jsonPrimitive.content)
        assertEquals(USER_ID, line.getValue("username").jsonPrimitive.content)
        val metric = line.getValue("_aws").jsonObject.getValue("CloudWatchMetrics").jsonArray.single().jsonObject
        assertEquals("Fitness", metric.getValue("Namespace").jsonPrimitive.content)
        assertEquals(
            "AccountDeletionStartFailed",
            metric.getValue("Metrics").jsonArray.single().jsonObject.getValue("Name").jsonPrimitive.content,
        )
        assertTrue(EMAIL !in lines.single())
    }

    @Test
    fun aDeletionThatStartsLogsNoMetric() {
        val lines = mutableListOf<String>()

        RequestAccountDeletion(disabler, starter, { lines += it })
            .operation().handle(ApiRequest(Caller(USER_ID, USER_ID), body("DELETE"), emptyMap(), emptyMap()))

        assertEquals(emptyList<String>(), lines)
    }

    /** DES-001 §9 "Deleted accounts": the token is still valid, the profile is gone and the account disabled. */
    @Test
    fun afterTheDeletionStartedAStillValidTokenGets404AndStoresNothing() {
        val profiles = InMemoryProfileStore()
        val exercises = InMemoryExerciseStore(profiles)
        val directory = mutableMapOf(USER_ID to Account(true, EMAIL, "2026-11-01", SIGNED_UP_AT))
        val started = mutableListOf<AccountDeletion>()
        val api =
            handler(
                store = profiles,
                accounts = FakeAccounts(directory),
                exercises = exercises,
                disabler = { directory[it] = directory.getValue(it).copy(enabled = false) },
                starter = { started += it },
            )
        assertEquals(200, api.call().status)
        assertEquals(202, api.delete(body("DELETE")).status)
        // The deletion function's first step.
        profiles.items.remove(started.single().userId)

        val read = api.call()
        val write = api.call(event(routeKey = "POST /exercises", body = """{"name":"Landmine Press","mainMuscleGroup":"shoulders"}"""))

        assertEquals(404, read.status)
        assertEquals(404, write.status)
        assertTrue(profiles.items.isEmpty() && exercises.items.isEmpty() && exercises.nameKeys.isEmpty())
    }
}
