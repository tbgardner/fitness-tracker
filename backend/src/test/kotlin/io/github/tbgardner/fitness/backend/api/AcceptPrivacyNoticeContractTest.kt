package io.github.tbgardner.fitness.backend.api

import com.fasterxml.jackson.databind.JsonNode
import io.github.tbgardner.fitness.backend.profile.Account
import io.github.tbgardner.fitness.shared.model.Profile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val ROUTE = "PUT /profile/privacy-notice"
private const val SHOWN = "2027-01-10"
private const val BODY = """{"privacyNoticeVersion":"$SHOWN"}"""

// PLAN-004/TASK-18 (ARCH-004 D-4, AP-2; CP-004/US-5.AC-3, BR-5): the contract test of acceptPrivacyNotice, against the merged
// document, and the gate on the other operations (US-5.AC-4).
class AcceptPrivacyNoticeContractTest {
    private val document: JsonNode = mergedOpenApiDocument()
    private val operation: JsonNode = document.path("paths").path("/profile/privacy-notice").path("put")
    private val providerAccount = Account(true, EMAIL, null, SIGNED_UP_AT)

    private fun accounts(account: Account? = providerAccount) =
        FakeAccounts(if (account == null) mutableMapOf() else mutableMapOf(USER_ID to account))

    private fun ApiHandler.accept(body: String? = BODY) = call(event(routeKey = ROUTE, body = body))

    private fun code(answer: Answer) = Json.parseToJsonElement(answer.body).jsonObject.getValue("code").jsonPrimitive.content

    @Test
    fun theRouterServesTheContractsOperationOnItsRoute() {
        assertEquals("acceptPrivacyNotice", operation.path("operationId").asText())

        val answer = handler(accounts = accounts()).accept()

        assertEquals(200, answer.status)
        assertTrue(""""operation":"acceptPrivacyNotice"""" in answer.log)
    }

    @Test
    fun theVersionIsRecordedAndTheProfileCreatedWithTheTimeOfTheStep() {
        val store = InMemoryProfileStore()
        val accounts = accounts()

        val answer = handler(store, accounts).accept()

        assertEquals(200, answer.status)
        operation.let { document.assertMatchesResponse(it, "200", answer) }
        assertEquals(listOf(USER_ID to SHOWN), accounts.recorded)
        assertEquals(Profile(USER_ID, EMAIL, SHOWN, NOW, NOW), store.items.values.single())
        assertEquals(
            """{"userId":"$USER_ID","email":"$EMAIL","privacyNoticeVersion":"$SHOWN","privacyAcceptedAt":"2026-12-07T08:00:00Z"}""",
            answer.body,
        )
        assertTrue(EMAIL !in answer.log)
    }

    @Test
    fun repeatingItChangesNothingAndAnswersTheStoredProfile() {
        val store = InMemoryProfileStore()
        val accounts = accounts()
        val handler = handler(store, accounts)
        val first = handler.accept()

        val second = handler.accept("""{"privacyNoticeVersion":"2027-02-02"}""")

        assertEquals(200, second.status)
        assertEquals(first.body, second.body)
        assertEquals(listOf(USER_ID to SHOWN), accounts.recorded)
        assertEquals(1, store.items.size)
    }

    @Test
    fun anAccountThatHasAVersionKeepsItAndGetsItsProfile() {
        val store = InMemoryProfileStore()
        val accounts = accounts(Account(true, EMAIL, "2026-11-01", SIGNED_UP_AT))

        val answer = handler(store, accounts).accept()

        assertEquals(200, answer.status)
        assertEquals(emptyList(), accounts.recorded)
        assertEquals(Profile(USER_ID, EMAIL, "2026-11-01", SIGNED_UP_AT, NOW), store.items.values.single())
    }

    @Test
    fun anUnknownOrDisabledAccountMatchesTheSchemaOfStatus404AndNothingIsWritten() {
        for (account in listOf(null, providerAccount.copy(enabled = false))) {
            val store = InMemoryProfileStore()
            val accounts = accounts(account)

            val answer = handler(store, accounts).accept()

            assertEquals(404, answer.status)
            document.assertMatchesResponse(operation, "404", answer)
            assertTrue(store.items.isEmpty() && accounts.recorded.isEmpty())
        }
    }

    @Test
    fun aBodyThatIsNotAnAcceptPrivacyNoticeRequestMatchesTheSchemaOfStatus422() {
        val bodies =
            listOf(null, "", "not json", "{}", """{"privacyNoticeVersion":""}""", """{"privacyNoticeVersion":"${"1".repeat(41)}"}""")
        for (body in bodies) {
            val store = InMemoryProfileStore()
            val accounts = accounts()

            val answer = handler(store, accounts).accept(body)

            assertEquals(422, answer.status, "body $body")
            document.assertMatchesResponse(operation, "422", answer)
            assertEquals("VALIDATION_ERROR", code(answer))
            assertTrue(store.items.isEmpty() && accounts.recorded.isEmpty(), "body $body")
        }
    }

    @Test
    fun aVersionOfFortyCharactersIsAccepted() {
        val answer = handler(accounts = accounts()).accept("""{"privacyNoticeVersion":"${"1".repeat(40)}"}""")

        assertEquals(200, answer.status)
    }

    // CP-004/US-5.AC-4, BR-5: until the notice is accepted, no operation but the two exempt ones runs.
    @Test
    fun everyOtherOperationIsRefusedWith403UntilTheNoticeIsAccepted() {
        val routes =
            listOf(
                "GET /profile" to null,
                "GET /exercises" to null,
                "POST /exercises" to """{"name":"Cable fly","mainMuscleGroup":"CHEST"}""",
                "GET /workouts" to null,
                "POST /workouts" to """{"performedAt":"2025-03-10T10:00:00Z","exercises":[]}""",
                "GET /workouts/{workoutId}" to null,
                "PUT /workouts/{workoutId}" to """{"performedAt":"2025-03-10T10:00:00Z","exercises":[]}""",
                "DELETE /workouts/{workoutId}" to null,
                "GET /exercises/{exerciseId}/previous-performance" to null,
                "GET /personal-records" to null,
            )
        for ((route, body) in routes) {
            val store = InMemoryProfileStore()
            val answer = handler(store, accounts()).call(event(routeKey = route, body = body))

            assertEquals(403, answer.status, route)
            // The contract declares 403 once, as the shared response; the other operations' own entries stay as they are.
            document.assertMatchesSchema(
                document.path(
                    "components",
                ).path("responses").path("PrivacyNoticeRequired").path("content").path("application/json").path("schema"),
                answer.body,
            )
            assertEquals("PRIVACY_NOTICE_REQUIRED", code(answer), route)
            assertTrue(store.items.isEmpty(), route)
            assertTrue(EMAIL !in answer.log && "Bearer" !in answer.log, route)
        }
    }

    @Test
    fun requestAccountDeletionIsNotGated() {
        val answer = handler(accounts = accounts()).call(event(routeKey = "POST /profile/deletion", body = """{"confirmation":"DELETE"}"""))

        assertEquals(202, answer.status)
    }

    @Test
    fun afterAcceptingTheOtherOperationsRun() {
        val handler = handler(accounts = accounts())
        handler.accept()

        assertEquals(200, handler.call(event(routeKey = "GET /profile")).status)
        assertEquals(200, handler.call(event(routeKey = "GET /exercises")).status)
    }

    @Test
    fun theGateLetsDeletedDisabledAndAcceptedAccountsThroughAsBefore() {
        // Deleted: the operation answers as before (404 for getProfile); disabled: the same; version present: 200.
        assertEquals(404, handler(accounts = accounts(null)).call().status)
        assertEquals(404, handler(accounts = accounts(providerAccount.copy(enabled = false))).call().status)
        assertEquals(200, handler(accounts = accounts(providerAccount.copy(privacyNoticeVersion = "2026-11-01"))).call().status)
    }

    @Test
    fun theGateReadsOnlyTheProfileWhenThereIsOne() {
        val store = InMemoryProfileStore()
        val accounts = accounts()
        val handler = handler(store, accounts)
        handler.accept()
        accounts.asked.clear()

        handler.call(event(routeKey = "GET /exercises"))

        assertEquals(emptyList(), accounts.asked)
    }
}
