package io.github.tbgardner.fitness.acceptance.rest

import io.github.tbgardner.fitness.acceptance.support.Catalogue
import io.github.tbgardner.fitness.acceptance.support.ApiUser
import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.acceptance.support.asOtherUser
import io.github.tbgardner.fitness.acceptance.support.create
import io.github.tbgardner.fitness.acceptance.support.errorOrFail
import io.github.tbgardner.fitness.acceptance.support.expectRejected
import io.github.tbgardner.fitness.acceptance.support.inSecondSession
import io.github.tbgardner.fitness.shared.api.ErrorCode
import io.github.tbgardner.fitness.shared.api.RestTimeInputDto
import io.github.tbgardner.fitness.shared.api.RestTimerInputDto
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Instant

private const val SQUAT = "back-squat"

/** Past moments (the day before the cases' run date), so that none counts as "in the future" for the server (ARCH-006 D-5). */
private fun at(time: String): Instant = Instant.parse("2026-12-27T${time}Z")

/** The rest times of ARCH-006-catalogue.yaml, by exercise id (TST-006 test_data: TC-6.1.2 compares the answer with that file). */
private val approvedRestTimes: Map<String, Int> by lazy {
    val file =
        generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "sdlc/artifacts/rest-timer/ARCH-006-catalogue.yaml") }
            .firstOrNull { it.isFile } ?: fail("ARCH-006-catalogue.yaml not found above ${File("").absoluteFile}")
    Catalogue.parseCatalogue(file.readLines()).associate { it.id to (it.rest ?: fail("${it.id} has no rest time in the file")) }
}

/** Rest settings over the HTTP API (CP-006/US-1.AC-2, US-6; ARCH-006 D-5), on dev with the test role. */
class RestSettingsTest {
    // TST-006 TC-1.2.4
    @Test
    fun tst_006_tc_1_2_4_aSecondSessionGetsTheRestTimerAsOn() = apiTest {
        // Given an account whose rest timer is off
        assertFalse(api.getRestSettings().timerOn, "given: the rest timer is off")

        // When one session turns it on, and a second session of the same account then asks for the rest settings
        api.setRestTimer(RestTimerInputDto(on = true, changedAt = at("10:00:00")))
        val second = inSecondSession { api.getRestSettings() }

        // Then the second session gets the rest timer as on
        assertTrue(second.timerOn, "the second session sees the rest timer as on")
    }

    // TST-006 TC-6.1.2
    @Test
    fun tst_006_tc_6_1_2_allSixtyCatalogueExercisesHaveTheApprovedRestTime() = apiTest {
        // Given an account without own rest times
        // When it asks for the rest settings
        val settings = api.getRestSettings()

        // Then all 60 exercises of the catalogue have a rest time, each exactly the one of the approved list
        assertEquals(60, approvedRestTimes.size, "the approved list has 60 exercises")
        assertTrue(settings.own.isEmpty(), "given: the account has no own rest times")
        assertEquals(approvedRestTimes, settings.predefined, "the predefined rest times are those of ARCH-006-catalogue.yaml")
        assertTrue(settings.predefined.values.all { it in setOf(180, 120, 60) }, "each is 3:00, 2:00 or 1:00")
    }

    // TST-006 TC-6.4.2
    @Test
    fun tst_006_tc_6_4_2_aSecondSessionGetsTheRestTimeTheFirstSet() = apiTest {
        // Given one account with two sessions
        // When the first session sets Back Squat to 2:00, and the second asks for the rest settings
        api.setRestTime(SQUAT, RestTimeInputDto(seconds = 120, changedAt = at("10:00:00")))
        val second = inSecondSession { api.getRestSettings() }

        // Then the second session gets 2:00 for Back Squat
        assertEquals(120, second.own[SQUAT], "the second session gets 2:00 for Back Squat")
    }

    // TST-006 TC-6.4.3
    @Test
    fun tst_006_tc_6_4_3_theLastChangeIsTheOneKept() = apiTest {
        // Given one account with two devices. Device A changed Back Squat to 2:00 at 10:00 without a connection;
        // device B changed it to 4:00 at 11:00 and sent it.
        inSecondSession { api.setRestTime(SQUAT, RestTimeInputDto(seconds = 240, changedAt = at("11:00:00"))) }

        // When device A sends its change at 12:00
        val answer = api.setRestTime(SQUAT, RestTimeInputDto(seconds = 120, changedAt = at("10:00:00")))

        // Then Back Squat has 4:00: the last change is the one kept
        assertEquals(240, answer.own[SQUAT], "the answer is the settings as kept")
        assertEquals(240, api.getRestSettings().own[SQUAT], "Back Squat has 4:00")
    }

    // TST-006 TC-6.4.4
    @Test
    fun tst_006_tc_6_4_4_anotherUserNeverSeesOrChangesTheRestSettingsOfAUser() = apiTest("user@example.com") {
        // Given user A with an own rest time of 2:00 for Back Squat, the rest timer on and a custom exercise "Sled Push"
        val sled = create("Sled Push", "legs")
        api.setRestTimer(RestTimerInputDto(on = true, changedAt = at("10:00:00")))
        api.setRestTime(SQUAT, RestTimeInputDto(seconds = 120, changedAt = at("10:00:00")))
        val before = api.getRestSettings()
        assertEquals(120, before.own[SQUAT], "given: A has 2:00 for Back Squat")
        assertTrue(before.timerOn, "given: A has the rest timer on")

        // When user B asks for the rest settings, and then tries to set a rest time of 1:30 for A's "Sled Push"
        val (atB, refused) =
            asOtherUser("other@example.com") {
                val read = api.getRestSettings()
                read to
                    expectRejected(404, "setting a rest time for another user's custom exercise") {
                        api.setRestTime(sled.id, RestTimeInputDto(seconds = 90, changedAt = at("11:00:00")))
                    }
            }

        // Then B gets the predefined 3:00 for Back Squat and the rest timer off; the attempt is refused as not found,
        // and A's settings are unchanged
        assertEquals(180, atB.predefined[SQUAT], "B gets the predefined 3:00 for Back Squat")
        assertTrue(atB.own.isEmpty(), "B has none of A's own rest times")
        assertFalse(atB.timerOn, "B gets the rest timer off")
        assertEquals(ErrorCode.NOT_FOUND, refused.errorOrFail().code, "the attempt is refused as not found")
        assertEquals(before, api.getRestSettings(), "A's settings are unchanged")
    }

    private suspend fun ApiUser.refusesAndKeepsThreeMinutes(seconds: Int) {
        // Given an account without own rest times
        assertTrue(api.getRestSettings().own.isEmpty(), "given: the account has no own rest times")

        // When the rest time shown is sent for Back Squat
        val e = expectRejected(422, "$seconds seconds for Back Squat") {
            api.setRestTime(SQUAT, RestTimeInputDto(seconds = seconds, changedAt = at("10:00:00")))
        }

        // Then it is refused as not valid, and Back Squat keeps 3:00
        assertEquals(ErrorCode.VALIDATION_ERROR, e.errorOrFail().code, "refused as not valid")
        val after = api.getRestSettings()
        assertEquals(null, after.own[SQUAT], "no own rest time of Back Squat was kept")
        assertEquals(180, after.predefined[SQUAT], "Back Squat keeps 3:00")
    }

    // TST-006 TC-6.5.2
    @Test
    fun tst_006_tc_6_5_2_0SecondsIsRefusedAsNotValid() = apiTest { refusesAndKeepsThreeMinutes(0) }

    // TST-006 TC-6.5.2
    @Test
    fun tst_006_tc_6_5_2_100Seconds1m40IsRefusedAsNotValid() = apiTest { refusesAndKeepsThreeMinutes(100) }

    // TST-006 TC-6.5.2
    @Test
    fun tst_006_tc_6_5_2_615Seconds10m15IsRefusedAsNotValid() = apiTest { refusesAndKeepsThreeMinutes(615) }
}
