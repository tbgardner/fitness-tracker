package io.github.tbgardner.fitness.backend.api

import com.fasterxml.jackson.databind.JsonNode
import io.github.tbgardner.fitness.backend.deletion.AccountDeletion
import io.github.tbgardner.fitness.backend.deletion.AccountDisabler
import io.github.tbgardner.fitness.backend.deletion.DeletionStarter
import io.github.tbgardner.fitness.backend.deletion.RequestAccountDeletion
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

// PLAN-001/TASK-32: the contract test of requestAccountDeletion: its route, its declared statuses, their schemas and error codes,
// and what happens to the account before the 202 answer (DES-001 AP-8, §9).
class RequestAccountDeletionContractTest {
    private val document: JsonNode = openApiDocument()
    private val operation: JsonNode = document.path("paths").path("/profile/deletion").path("post")

    /** What was done to the account, in order. */
    private val calls = mutableListOf<String>()
    private val disabler = AccountDisabler { calls += "disable $it" }
    private val starter = DeletionStarter { calls += "start ${it.userId} ${it.username}" }

    private fun body(confirmEmail: String) = ApiJson.encodeToString(AccountDeletionRequestDto(confirmEmail))

    private fun ApiHandler.delete(body: String?) = call(event(routeKey = ROUTE, body = body))

    @Test
    fun theAccountsEmailIsAcceptedWith202AfterTheAccountIsDisabledAndTheDeletionStarted() {
        assertEquals("requestAccountDeletion", operation.path("operationId").asText())

        val answer = handler(disabler = disabler, starter = starter).delete(body(EMAIL))

        assertEquals(202, answer.status)
        assertTrue(!operation.path("responses").path("202").isMissingNode)
        // The contract declares no body for 202.
        assertTrue(operation.path("responses").path("202").path("content").isMissingNode)
        assertEquals("", answer.body)
        assertEquals(listOf("disable $USER_ID", "start $USER_ID $USER_ID"), calls)
        assertTrue(""""operation":"requestAccountDeletion"""" in answer.log)
        assertTrue(EMAIL !in answer.log)
    }

    @Test
    fun anotherEmailIsEmailMismatchAndNothingHappens() {
        for (typed in listOf("other@example.com", "", " $EMAIL", EMAIL.uppercase())) {
            val answer = handler(disabler = disabler, starter = starter).delete(body(typed))

            assertEquals(422, answer.status, typed)
            document.assertMatchesResponse(operation, "422", answer)
            assertTrue(""""code":"EMAIL_MISMATCH"""" in answer.body, answer.body)
            assertTrue(EMAIL !in answer.body && EMAIL !in answer.log)
        }
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun aBodyThatIsNotAnAccountDeletionRequestIsAValidationError() {
        for (body in listOf(null, "", "{", "[]", "{}", """{"confirmEmail":null}""", """{"confirmEmail":5}""")) {
            val answer = handler(disabler = disabler, starter = starter).delete(body)

            assertEquals(422, answer.status, "body $body")
            document.assertMatchesResponse(operation, "422", answer)
            assertTrue(""""code":"VALIDATION_ERROR"""" in answer.body, answer.body)
        }
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun otherPropertiesAreIgnored() {
        val answer = handler(disabler = disabler, starter = starter).delete("""{"confirmEmail":"$EMAIL","other":1}""")

        assertEquals(202, answer.status)
    }

    @Test
    fun anAccountThatIsAlreadyDisabledCanBeDeletedAgain() {
        val accounts = FakeAccounts(mutableMapOf(USER_ID to Account(false, EMAIL, "2026-11-01", SIGNED_UP_AT)))

        val answer = handler(accounts = accounts, disabler = disabler, starter = starter).delete(body(EMAIL))

        assertEquals(202, answer.status)
        assertEquals(listOf("disable $USER_ID", "start $USER_ID $USER_ID"), calls)
    }

    @Test
    fun anAccountThatNoLongerExistsHasNoEmailToMatch() {
        val answer = handler(accounts = FakeAccounts(mutableMapOf()), disabler = disabler, starter = starter).delete(body(EMAIL))

        assertEquals(422, answer.status)
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun nothingIsStartedForAnAccountThatCouldNotBeDisabled() {
        val answer = handler(disabler = { error("unavailable") }, starter = starter).delete(body(EMAIL))

        assertEquals(500, answer.status)
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun aDeletionThatCouldNotBeStartedIsNotAccepted() {
        val answer = handler(disabler = disabler, starter = { error("unavailable") }).delete(body(EMAIL))

        assertEquals(500, answer.status)
    }

    @Test
    fun aDeletionThatCouldNotBeStartedLogsTheMetricWithTheUserIdAndUsernameButNoEmail() {
        val lines = mutableListOf<String>()
        val request = RequestAccountDeletion(FakeAccounts(), disabler, { error("unavailable") }, { lines += it })

        val failure = runCatching {
            request.operation().handle(ApiRequest(Caller(USER_ID, USER_ID), body(EMAIL), emptyMap(), emptyMap()))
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

        RequestAccountDeletion(FakeAccounts(), disabler, starter, { lines += it })
            .operation().handle(ApiRequest(Caller(USER_ID, USER_ID), body(EMAIL), emptyMap(), emptyMap()))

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
        assertEquals(202, api.delete(body(EMAIL)).status)
        // The deletion function's first step.
        profiles.items.remove(started.single().userId)

        val read = api.call()
        val write = api.call(event(routeKey = "POST /exercises", body = """{"name":"Landmine Press","mainMuscleGroup":"shoulders"}"""))

        assertEquals(404, read.status)
        assertEquals(404, write.status)
        assertTrue(profiles.items.isEmpty() && exercises.items.isEmpty() && exercises.nameKeys.isEmpty())
    }
}
