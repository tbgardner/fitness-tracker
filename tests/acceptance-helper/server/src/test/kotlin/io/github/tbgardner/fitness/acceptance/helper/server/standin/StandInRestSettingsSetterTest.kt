package io.github.tbgardner.fitness.acceptance.helper.server.standin

import io.github.tbgardner.fitness.acceptance.helper.HelperRestKept
import io.github.tbgardner.fitness.acceptance.helper.HelperRestSettings
import io.github.tbgardner.fitness.backend.api.ApiRequest
import io.github.tbgardner.fitness.backend.api.Operation
import io.github.tbgardner.fitness.backend.api.Router
import io.github.tbgardner.fitness.backend.api.jsonResponse
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.RestSettingsDto
import io.github.tbgardner.fitness.shared.api.RestTimeInputDto
import io.github.tbgardner.fitness.shared.api.RestTimerInputDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The stand-in's setRestSettings (PLAN-006/TASK-8), against a router that stands in for the backend's three operations. */
class StandInRestSettingsSetterTest {
    private val state = StandInState()
    private val tokens = TokenIssuer()
    private val calls = mutableListOf<String>()
    private var timerOn = false
    private val own = mutableMapOf<String, Int>()

    private fun settings() = RestSettingsDto(timerOn, emptyMap(), 120, own.toMap())

    private val router =
        Router(
            listOf(
                Operation("getRestSettings", "GET /rest-settings") {
                    calls += "GET /rest-settings"
                    jsonResponse(200, RestSettingsDto.serializer(), settings())
                },
                Operation("setRestTimer", "PUT /rest-settings/timer") { request: ApiRequest ->
                    calls += "PUT /rest-settings/timer"
                    timerOn = ApiJson.decodeFromString(RestTimerInputDto.serializer(), request.body!!).on
                    jsonResponse(200, RestSettingsDto.serializer(), settings())
                },
                Operation("setRestTime", "PUT /rest-settings/exercises/{exerciseId}") { request: ApiRequest ->
                    calls += "PUT /rest-settings/exercises/${request.pathParameters["exerciseId"]}"
                    own[request.pathParameters.getValue("exerciseId")] =
                        ApiJson.decodeFromString(RestTimeInputDto.serializer(), request.body!!).seconds
                    jsonResponse(200, RestSettingsDto.serializer(), settings())
                },
            ),
        )
    private val setter = StandInRestSettingsSetter(state, ApiGateway(router, tokens), tokens)

    init {
        state.add(StandInUser("lifter@example.com", password = "Lift2026", privacyVersion = "2026-12-07").also { it.confirmed = true })
    }

    @Test
    fun `a rest time of 15 seconds goes to the exercise's route and comes back as kept`() {
        val kept = setter.set("lifter@example.com", "Lift2026", HelperRestSettings(exerciseId = "back-squat", seconds = 15))
        assertEquals(HelperRestKept(timerOn = false, ownSeconds = 15), kept)
        assertEquals(listOf("PUT /rest-settings/exercises/back-squat"), calls)
    }

    @Test
    fun `the timer is set on its own route and the answer has no own time`() {
        val kept = setter.set("lifter@example.com", "Lift2026", HelperRestSettings(timerOn = true))
        assertEquals(HelperRestKept(timerOn = true, ownSeconds = null), kept)
        assertEquals(listOf("PUT /rest-settings/timer"), calls)
    }

    @Test
    fun `both together make both calls and answer the last state`() {
        val kept = setter.set("lifter@example.com", "Lift2026", HelperRestSettings(timerOn = true, exerciseId = "leg-press", seconds = 30))
        assertEquals(HelperRestKept(timerOn = true, ownSeconds = 30), kept)
        assertEquals(listOf("PUT /rest-settings/timer", "PUT /rest-settings/exercises/leg-press"), calls)
    }

    @Test
    fun `a wrong password is refused before any call`() {
        assertFailsWith<IllegalStateException> {
            setter.set("lifter@example.com", "wrong", HelperRestSettings(timerOn = true))
        }
        assertEquals(emptyList(), calls)
    }
}
