package io.github.tbgardner.fitness.backend.api

import com.fasterxml.jackson.databind.JsonNode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// PLAN-006/TASK-12: the contract tests of getRestSettings, setRestTimer and setRestTime against ARCH-006.openapi.yaml, and the
// unit cases of the task: a newer kept change wins and the answer is the settings as kept; a deleted account answers 404;
// 0, 100 and 615 seconds answer 422 on `seconds`.
class RestSettingsContractTest {
    private val document: JsonNode = mergedOpenApiDocumentWithArch006()
    private val get: JsonNode = document.path("paths").path("/rest-settings").path("get")
    private val timer: JsonNode = document.path("paths").path("/rest-settings/timer").path("put")
    private val time: JsonNode = document.path("paths").path("/rest-settings/exercises/{exerciseId}").path("put")

    private fun ApiHandler.get() = call(event(routeKey = "GET /rest-settings"))

    private fun ApiHandler.timer(body: String?) = call(event(routeKey = "PUT /rest-settings/timer", body = body))

    private fun ApiHandler.time(exerciseId: String, body: String?) =
        call(event(routeKey = "PUT /rest-settings/exercises/{exerciseId}", body = body, pathParameters = mapOf("exerciseId" to exerciseId)))

    private fun timerBody(on: Boolean, changedAt: String) = """{"on":$on,"changedAt":"$changedAt"}"""

    private fun timeBody(seconds: Int, changedAt: String) = """{"seconds":$seconds,"changedAt":"$changedAt"}"""

    @Test
    fun theRouterServesTheContractsOperationsOnTheirRoutes() {
        assertEquals("getRestSettings", get.path("operationId").asText())
        assertEquals("setRestTimer", timer.path("operationId").asText())
        assertEquals("setRestTime", time.path("operationId").asText())

        assertTrue(""""operation":"getRestSettings"""" in handler().get().log)
        assertTrue(""""operation":"setRestTimer"""" in handler().timer(timerBody(true, "2026-12-07T07:00:00Z")).log)
        assertTrue(""""operation":"setRestTime"""" in handler().time("back-squat", timeBody(120, "2026-12-07T07:00:00Z")).log)
    }

    @Test
    fun anAccountThatNeverChangedAnythingGetsTheTimerOffNoOwnTimesAndEveryPredefinedOne() {
        val answer = handler().get()

        assertEquals(200, answer.status)
        document.assertMatchesResponse(get, "200", answer)
        assertTrue(""""timerOn":false""" in answer.body && """"own":{}""" in answer.body && """"predefinedCustom":60""" in answer.body)
        assertEquals(
            60,
            Regex(""""[a-z0-9-]+":(180|120|60)""").findAll(answer.body.substringAfter("predefined\":{").substringBefore("}")).count(),
        )
    }

    @Test
    fun theTimerSetIsKeptAndAnswered() {
        val handler = handler()

        val answer = handler.timer(timerBody(true, "2026-12-07T07:00:00Z"))

        assertEquals(200, answer.status)
        document.assertMatchesSchema(timer.at("/requestBody/content/application~1json/schema"), timerBody(true, "2026-12-07T07:00:00Z"))
        document.assertMatchesResponse(timer, "200", answer)
        assertTrue(""""timerOn":true""" in answer.body)
        assertTrue(""""timerOn":true""" in handler.get().body)
    }

    @Test
    fun aNewerKeptChangeWinsAndTheAnswerIsTheSettingsAsKept() {
        val handler = handler()
        handler.time("back-squat", timeBody(240, "2026-12-07T07:00:00Z"))
        handler.timer(timerBody(true, "2026-12-07T07:00:00Z"))

        val oldTime = handler.time("back-squat", timeBody(120, "2026-12-07T06:00:00Z"))
        val oldTimer = handler.timer(timerBody(false, "2026-12-07T06:00:00Z"))

        for (answer in listOf(oldTime, oldTimer)) {
            assertEquals(200, answer.status)
            assertTrue(""""back-squat":240""" in answer.body.substringAfter("\"own\""), answer.body)
            assertTrue(""""timerOn":true""" in answer.body, answer.body)
            document.assertMatchesResponse(time, "200", answer)
        }
    }

    @Test
    fun aChangeThatIsNotOlderIsKept() {
        val handler = handler()
        handler.time("back-squat", timeBody(240, "2026-12-07T07:00:00Z"))

        val answer = handler.time("back-squat", timeBody(120, "2026-12-07T07:00:00Z"))

        assertTrue(""""back-squat":120""" in answer.body.substringAfter("\"own\""), answer.body)
    }

    @Test
    fun aMomentInTheFutureCountsAsNow() {
        val handler = handler()
        // Kept with a time of "now" (08:00), not of the year 2099: a change of 07:59 afterwards is older and loses, one of 08:00 wins.
        handler.time("back-squat", timeBody(240, "2099-01-01T00:00:00Z"))

        val older = handler.time("back-squat", timeBody(120, "2026-12-07T07:59:00Z"))
        assertTrue(""""back-squat":240""" in older.body.substringAfter("\"own\""), older.body)

        val later = handler.time("back-squat", timeBody(105, "2026-12-07T08:00:00Z"))
        assertTrue(""""back-squat":105""" in later.body.substringAfter("\"own\""), later.body)
    }

    @Test
    fun anOwnTimeEqualToThePredefinedOneIsStillOwn() {
        val answer = handler().time("back-squat", timeBody(180, "2026-12-07T07:00:00Z"))

        assertTrue(""""own":{"back-squat":180}""" in answer.body, answer.body)
    }

    @Test
    fun aCustomExerciseOfTheCallerCanBeSetAnotherUsersCanNot() {
        val store = InMemoryProfileStore()
        val handler = handler(store)
        val created = handler.call(event(routeKey = "POST /exercises", body = """{"name":"Sled Push","mainMuscleGroup":"legs"}"""))
        val id = Regex(""""id":"([^"]+)"""").find(created.body)!!.groupValues[1]

        val own = handler.time(id, timeBody(90, "2026-12-07T07:00:00Z"))
        val other = handler.call(
            event(
                claims = mapOf("token_use" to "access", "sub" to "other", "username" to "other"),
                routeKey = "PUT /rest-settings/exercises/{exerciseId}",
                body = timeBody(90, "2026-12-07T07:00:00Z"),
                pathParameters = mapOf("exerciseId" to id),
            ),
        )

        assertEquals(200, own.status)
        assertEquals(404, other.status)
        document.assertMatchesResponse(time, "404", other)
    }

    @Test
    fun anUnknownExerciseAnswers404() {
        val answer = handler().time("no-such-exercise", timeBody(90, "2026-12-07T07:00:00Z"))

        assertEquals(404, answer.status)
        document.assertMatchesResponse(time, "404", answer)
    }

    @Test
    fun aDeletedAccountAnswers404ForBothWritesAndKeepsNothing() {
        val handler = handler(accounts = FakeAccounts(mutableMapOf()))

        val answerTimer = handler.timer(timerBody(true, "2026-12-07T07:00:00Z"))
        val answerTime = handler.time("back-squat", timeBody(120, "2026-12-07T07:00:00Z"))

        for (answer in listOf(answerTimer, answerTime)) {
            assertEquals(404, answer.status)
            document.assertMatchesResponse(timer, "404", answer)
        }
    }

    @Test
    fun zeroOneHundredAndSixHundredFifteenSecondsAnswer422OnSeconds() {
        for (seconds in listOf(0, 100, 615, 14, 16, 601, -15)) {
            val handler = handler()

            val answer = handler.time("back-squat", timeBody(seconds, "2026-12-07T07:00:00Z"))

            assertEquals(422, answer.status, "$seconds seconds")
            assertTrue(""""code":"VALIDATION_ERROR"""" in answer.body && """"field":"${'$'}.seconds"""" in answer.body, answer.body)
            document.assertMatchesResponse(time, "422", answer)
            assertTrue(""""own":{}""" in handler.get().body, "nothing is kept for $seconds seconds")
        }
    }

    @Test
    fun theBoundsAreValid() {
        for (seconds in listOf(15, 600, 90)) {
            assertEquals(200, handler().time("back-squat", timeBody(seconds, "2026-12-07T07:00:00Z")).status, "$seconds seconds")
        }
    }

    @Test
    fun anInputThatIsNotValidAnswers422() {
        val handler = handler()
        for (body in listOf(
            null,
            "",
            "{}",
            "not json",
            """{"seconds":"x","changedAt":"2026-12-07T07:00:00Z"}""",
            """{"seconds":90,"changedAt":"yesterday"}""",
        )) {
            val answer = handler.time("back-squat", body)
            assertEquals(422, answer.status, "$body")
            document.assertMatchesResponse(time, "422", answer)
        }
        for (body in listOf(null, "{}", """{"on":true}""", """{"on":"yes","changedAt":"2026-12-07T07:00:00Z"}""")) {
            val answer = handler.timer(body)
            assertEquals(422, answer.status, "$body")
            document.assertMatchesResponse(timer, "422", answer)
        }
    }

    @Test
    fun nothingLogsARestTimeOrASetting() {
        val handler = handler()
        val logs = listOf(
            handler.get().log,
            handler.timer(timerBody(true, "2026-12-07T07:00:00Z")).log,
            handler.time("back-squat", timeBody(135, "2026-12-07T07:00:00Z")).log,
        ).joinToString()

        assertFalse("135" in logs || "back-squat" in logs || "timerOn" in logs, logs)
    }

    @Test
    fun theUserIsTheTokensAndNeverTheRequests() {
        val handler = handler()
        handler.time("back-squat", timeBody(120, "2026-12-07T07:00:00Z"))
        val other = handler.call(
            event(
                claims = mapOf("token_use" to "access", "sub" to "other", "username" to "other"),
                routeKey = "GET /rest-settings",
                body = """{"userId":"$USER_ID"}""",
                queryParameters = mapOf("userId" to USER_ID),
            ),
        )

        assertTrue(""""own":{}""" in other.body, other.body)
    }
}
