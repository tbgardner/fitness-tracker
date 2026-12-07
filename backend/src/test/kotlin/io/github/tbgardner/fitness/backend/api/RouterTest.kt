package io.github.tbgardner.fitness.backend.api

import io.github.tbgardner.fitness.backend.profile.AccountDirectory
import io.github.tbgardner.fitness.shared.api.ErrorCode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// PLAN-001/TASK-28: the router, the error model and the structured logs (DES-001 D-4, §8 NFR-2, NFR-8).
class RouterTest {
    @Test
    fun aRequestIsLoggedAsOneJsonLineWithRequestIdAndUserId() {
        val answer = handler().call()

        assertEquals(
            """{"level":"INFO","requestId":"request-1","userId":"$USER_ID","operation":"getProfile","status":200}""" + "\n",
            answer.log,
        )
    }

    @Test
    fun anUnexpectedFailureAnswers500AndLogsItsTypeButNeverItsMessage() {
        val failing = AccountDirectory { throw IllegalStateException("could not read $EMAIL") }

        val answer = handler(accounts = failing).call()

        assertEquals(500, answer.status)
        assertEquals("""{"message":"Internal Server Error"}""", answer.body)
        val line = Json.parseToJsonElement(answer.log).jsonObject
        assertEquals("ERROR", line.getValue("level").jsonPrimitive.content)
        assertEquals("request-1", line.getValue("requestId").jsonPrimitive.content)
        assertEquals(USER_ID, line.getValue("userId").jsonPrimitive.content)
        assertTrue("java.lang.IllegalStateException" in answer.log)
        assertFalse(EMAIL in answer.log)
        assertFalse("could not read" in answer.log)
        assertFalse("header.payload.signature" in answer.log)
    }

    @Test
    fun aRouteTheRouterDoesNotServeIsNotFound() {
        val answer = handler().call(event(routeKey = "GET /unknown"))

        assertEquals(404, answer.status)
        assertEquals("""{"code":"NOT_FOUND","message":"Not found"}""", answer.body)
    }

    @Test
    fun anEventThatIsNotJsonAnswers500() {
        val answer = handler().call("not json")

        assertEquals(500, answer.status)
        assertTrue(""""userId":null""" in answer.log)
    }

    @Test
    fun anOperationsErrorIsAnsweredWithTheContractsErrorSchema() {
        val router =
            Router(
                listOf(
                    Operation("createExercise", "POST /exercises") { throw ApiError(422, ErrorCode.VALIDATION_ERROR, "Required", "name") },
                ),
            )

        val response = router.route(event(routeKey = "POST /exercises")) {}

        assertEquals(ApiResponse(422, """{"code":"VALIDATION_ERROR","message":"Required","field":"name"}"""), response)
    }
}
