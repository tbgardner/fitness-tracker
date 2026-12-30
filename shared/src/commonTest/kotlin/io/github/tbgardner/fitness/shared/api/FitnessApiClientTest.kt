package io.github.tbgardner.fitness.shared.api

import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class FitnessApiClientTest {
    private val requests = mutableListOf<HttpRequestData>()

    private fun client(
        baseUrl: String = "https://api.example.com",
        token: AccessTokenProvider = AccessTokenProvider { "test-access-token" },
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = { respondJson("{}") },
    ): FitnessApiClient {
        val engine =
            MockEngine { request ->
                requests += request
                handler(this, request)
            }
        return FitnessApiClient(baseUrl, token, engine)
    }

    private val profileJson =
        """{"userId":"a1b2c3d4-0000-4000-8000-000000000001","email":"test.user@example.com",""" +
            """"privacyNoticeVersion":"2026-11-01","privacyAcceptedAt":"2026-11-19T16:45:00Z"}"""

    @Test
    fun sendsTheCognitoAccessTokenAsBearer() = runTest {
        client { respondJson(profileJson) }.use { it.getProfile() }
        assertEquals("Bearer test-access-token", requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun asksForTheTokenBeforeEveryRequest() = runTest {
        val tokens = ArrayDeque(listOf("first-token", "refreshed-token"))
        client(token = { tokens.removeFirst() }) { respondJson("[]") }.use {
            it.listExercises()
            it.listExercises()
        }
        assertEquals(listOf("Bearer first-token", "Bearer refreshed-token"), requests.map { it.headers[HttpHeaders.Authorization] })
    }

    @Test
    fun sendsNoAuthorizationHeaderWithoutAToken() = runTest {
        client(token = { null }) { respondJson("[]") }.use { it.listPersonalRecords() }
        assertNull(requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun buildsOperationUrlsFromTheBaseUrl() = runTest {
        client(baseUrl = "https://api.example.com/dev") { respondJson(profileJson) }.use { it.getProfile() }
        assertEquals("https://api.example.com/dev/profile", requests.single().url.toString())
    }

    @Test
    fun readsTheProfile() = runTest {
        val profile = client { respondJson(profileJson) }.use { it.getProfile() }
        assertEquals(ApiSamples.bySchema.getValue("Profile").single().value, profile)
        assertEquals(HttpMethod.Get, requests.single().method)
        assertEquals("/profile", requests.single().url.encodedPath)
    }

    @Test
    fun createsAWorkoutWithAJsonBody() = runTest {
        val workoutJson = ApiJson.encodeToString(WorkoutDto.serializer(), ApiSamples.workout)
        val created =
            client { respondJson(workoutJson, HttpStatusCode.Created) }.use { it.createWorkout(ApiSamples.workoutInput) }

        assertEquals(ApiSamples.workout, created)
        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("/workouts", request.url.encodedPath)
        val body = request.body as TextContent
        assertEquals(ContentType.Application.Json, body.contentType.withoutParameters())
        assertEquals(ApiJson.encodeToString(WorkoutInputDto.serializer(), ApiSamples.workoutInput), body.text)
    }

    @Test
    fun sendsPreviousPerformanceQueryParameters() = runTest {
        val before = PerformedAt.parse("2026-11-19T18:30:00+02:00")
        client { respondJson("""{"previous":null}""") }.use {
            assertNull(it.getPreviousPerformance("barbell-bench-press", before).previous)
            it.getPreviousPerformance("barbell-bench-press", before, excludeWorkoutId = ApiSamples.WORKOUT_ID)
        }

        val (first, second) = requests
        assertEquals("/exercises/barbell-bench-press/previous-performance", first.url.encodedPath)
        assertEquals("2026-11-19T18:30:00+02:00", first.url.parameters["before"])
        assertNull(first.url.parameters["excludeWorkoutId"])
        assertEquals(ApiSamples.WORKOUT_ID, second.url.parameters["excludeWorkoutId"])
    }

    @Test
    fun sendsTheCalendarDateRange() = runTest {
        client { respondJson("[]") }.use { it.listWorkouts(LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-30")) }
        val url = requests.single().url
        assertEquals("/workouts", url.encodedPath)
        assertEquals("2026-11-01", url.parameters["from"])
        assertEquals("2026-11-30", url.parameters["to"])
    }

    @Test
    fun updatesAndDeletesAWorkoutById() = runTest {
        val workoutJson = ApiJson.encodeToString(WorkoutDto.serializer(), ApiSamples.workout)
        client { request ->
            if (request.method == HttpMethod.Delete) respond("", HttpStatusCode.NoContent) else respondJson(workoutJson)
        }.use {
            it.updateWorkout(ApiSamples.WORKOUT_ID, ApiSamples.workoutInput)
            it.deleteWorkout(ApiSamples.WORKOUT_ID)
        }
        assertEquals(listOf(HttpMethod.Put, HttpMethod.Delete), requests.map { it.method })
        assertEquals(listOf("/workouts/${ApiSamples.WORKOUT_ID}"), requests.map { it.url.encodedPath }.distinct())
    }

    @Test
    fun requestsAccountDeletionWithTheConfirmationWord() = runTest {
        val accepted =
            client { respondJson("""{"appleAccessRemoved":false}""", HttpStatusCode.Accepted) }.use {
                it.requestAccountDeletion(AccountDeletionRequestDto(confirmation = "delete"))
            }
        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("/profile/deletion", request.url.encodedPath)
        assertEquals("""{"confirmation":"delete"}""", (request.body as TextContent).text)
        assertEquals(AccountDeletionAcceptedDto(appleAccessRemoved = false), accepted)
    }

    @Test
    fun acceptsThePrivacyNotice() = runTest {
        val profile =
            client { respondJson(profileJson) }.use { it.acceptPrivacyNotice(AcceptPrivacyNoticeRequestDto("2026-11-01")) }
        val request = requests.single()
        assertEquals(HttpMethod.Put, request.method)
        assertEquals("/profile/privacy-notice", request.url.encodedPath)
        assertEquals("""{"privacyNoticeVersion":"2026-11-01"}""", (request.body as TextContent).text)
        assertEquals("2026-11-01", profile.privacyNoticeVersion)
    }

    @Test
    fun throwsThePrivacyNoticeRequiredErrorForA403() = runTest {
        val errorJson = """{"code":"PRIVACY_NOTICE_REQUIRED","message":"The privacy notice is not accepted"}"""
        val e =
            assertFailsWith<ApiException> {
                client { respondJson(errorJson, HttpStatusCode.Forbidden) }.use { it.getProfile() }
            }
        assertEquals(403, e.status)
        assertEquals(ErrorDto(ErrorCode.PRIVACY_NOTICE_REQUIRED, "The privacy notice is not accepted"), e.error)
    }

    @Test
    fun throwsTheContractErrorForAFailedRequest() = runTest {
        val errorJson = """{"code":"FUTURE_DATE","message":"The workout date is in the future","field":"$.performedAt"}"""
        val e =
            assertFailsWith<ApiException> {
                client { respondJson(errorJson, HttpStatusCode.UnprocessableEntity) }.use { it.createWorkout(ApiSamples.workoutInput) }
            }
        assertEquals(422, e.status)
        assertEquals(ErrorDto(ErrorCode.FUTURE_DATE, "The workout date is in the future", "$.performedAt"), e.error)
    }

    @Test
    fun throwsWithoutAnErrorWhenTheBodyIsNotOne() = runTest {
        val e =
            assertFailsWith<ApiException> {
                val failing = client { respond("Service Unavailable", HttpStatusCode.ServiceUnavailable) }
                failing.use { it.getWorkout(ApiSamples.WORKOUT_ID) }
            }
        assertEquals(503, e.status)
        assertNull(e.error)
    }

    @Test
    fun readsAnAnswerWithAnUnknownProperty() = runTest {
        val json = ApiJson.encodeToString(RestSettingsDto.serializer(), ApiSamples.restSettings).removeSuffix("}") + ""","later":1}"""
        val settings = client { respondJson(json) }.use { it.getRestSettings() }
        assertEquals(ApiSamples.restSettings, settings)
    }

    @Test
    fun readsTheRestSettings() = runTest {
        val json = ApiJson.encodeToString(RestSettingsDto.serializer(), ApiSamples.restSettings)
        assertEquals(ApiSamples.restSettings, client { respondJson(json) }.use { it.getRestSettings() })
        assertEquals(HttpMethod.Get, requests.single().method)
        assertEquals("/rest-settings", requests.single().url.encodedPath)
    }

    @Test
    fun setsTheRestTimerAndTheRestTimeOfAnExercise() = runTest {
        val json = ApiJson.encodeToString(RestSettingsDto.serializer(), ApiSamples.restSettings)
        val changedAt = ApiSamples.createdAt
        client { respondJson(json) }.use {
            assertEquals(ApiSamples.restSettings, it.setRestTimer(RestTimerInputDto(on = true, changedAt = changedAt)))
            assertEquals(
                ApiSamples.restSettings,
                it.setRestTime("barbell-bench-press", RestTimeInputDto(seconds = 150, changedAt = changedAt)),
            )
        }
        val (timer, time) = requests
        assertEquals(HttpMethod.Put, timer.method)
        assertEquals("/rest-settings/timer", timer.url.encodedPath)
        assertEquals("""{"on":true,"changedAt":"2026-11-19T16:45:00Z"}""", (timer.body as TextContent).text)
        assertEquals(HttpMethod.Put, time.method)
        assertEquals("/rest-settings/exercises/barbell-bench-press", time.url.encodedPath)
        assertEquals("""{"seconds":150,"changedAt":"2026-11-19T16:45:00Z"}""", (time.body as TextContent).text)
    }

    @Test
    fun aSetWithoutASetTimeIsSentWithoutFinishedAt() = runTest {
        val workoutJson = ApiJson.encodeToString(WorkoutDto.serializer(), ApiSamples.workout)
        client { respondJson(workoutJson, HttpStatusCode.Created) }.use { it.createWorkout(ApiSamples.workoutInput) }
        val text = (requests.single().body as TextContent).text
        assertEquals(false, "finishedAt" in text)
        assertEquals(false, "null" in text)
    }
}

private fun MockRequestHandleScope.respondJson(json: String, status: HttpStatusCode = HttpStatusCode.OK): HttpResponseData =
    respond(json, status, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
