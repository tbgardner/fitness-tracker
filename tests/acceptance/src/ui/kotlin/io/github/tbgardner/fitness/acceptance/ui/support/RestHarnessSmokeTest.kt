@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.rest.RestAlertState
import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.RestTimeInputDto
import io.github.tbgardner.fitness.shared.api.RestTimerInputDto
import io.github.tbgardner.fitness.shared.auth.SessionState
import io.github.tbgardner.fitness.shared.rest.UserTimer
import kotlinx.coroutines.delay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * Harness smoke tests (PLAN-006/TASK-6; no case id). Each proves one part of the rest harness without any rest timer feature, the
 * way the ui cases will use it, against the app as it is.
 */
class RestHarnessSmokeTest {
    private val at = FixedTime.DRAFT_NOW

    @Test
    fun `harness smoke test rest settings are kept per account, by changedAt, and a predefined time can change`() = runComposeUiTest {
        val api = DraftApi()
        val mine = api.client("account-1")
        val other = api.client("account-2")

        // A scenario without rest settings of its own gets the predefined answer
        val first = mine.getRestSettings()
        assertEquals(false, first.timerOn)
        assertEquals(emptyMap(), first.own)
        assertEquals(180, first.predefined["barbell-bench-press"])
        assertEquals(120, first.predefined["barbell-row"])
        assertEquals(60, first.predefined["dumbbell-fly"])
        assertEquals(60, first.predefinedCustom)
        assertEquals(60, first.predefined.size)

        // The timer and an exercise's own time are kept, for this account only; no other exercise changes
        assertEquals(true, mine.setRestTimer(RestTimerInputDto(true, at)).timerOn)
        val set = mine.setRestTime("barbell-bench-press", RestTimeInputDto(90, at))
        assertEquals(mapOf("barbell-bench-press" to 90), set.own)
        assertEquals(false, other.getRestSettings().timerOn)
        assertEquals(emptyMap(), other.getRestSettings().own)

        // An older change is not kept; the answer is the kept state; a newer one wins
        assertEquals(true, mine.setRestTimer(RestTimerInputDto(false, at - 1.seconds)).timerOn)
        assertEquals(90, mine.setRestTime("barbell-bench-press", RestTimeInputDto(30, at - 1.seconds)).own["barbell-bench-press"])
        assertEquals(false, mine.setRestTimer(RestTimerInputDto(false, at + 1.seconds)).timerOn)
        assertEquals(30, mine.setRestTime("barbell-bench-press", RestTimeInputDto(30, at + 1.seconds)).own["barbell-bench-press"])

        // A predefined time changes in the answer and leaves the own time alone (CP-006/US-6.AC-7)
        api.rest.setPredefined("barbell-row", 150)
        val changed = mine.getRestSettings()
        assertEquals(150, changed.predefined["barbell-row"])
        assertEquals(30, changed.own["barbell-bench-press"])
        assertTrue(api.requests.all { it.path.startsWith("/rest-settings") }, "every request was a rest-settings one, and was counted")

        // A moment in the future counts as the server's now: a later change, dated after that now, still wins
        val server = SetClock(at + 1.minutes)
        api.serverClock = server
        assertEquals(45, mine.setRestTime("barbell-row", RestTimeInputDto(45, at + 1.hours)).own["barbell-row"])
        server.set(at + 3.minutes)
        assertEquals(60, mine.setRestTime("barbell-row", RestTimeInputDto(60, at + 2.minutes)).own["barbell-row"])

        // An unknown exercise is 404, a time that is not a step is 422
        assertEquals(404, assertFailsWith<ApiException> { mine.setRestTime("no-such-exercise", RestTimeInputDto(60, at)) }.status)
        assertEquals(422, assertFailsWith<ApiException> { mine.setRestTime("barbell-row", RestTimeInputDto(20, at)) }.status)
    }

    @Test
    fun `harness smoke test a clock that the test sets and moves, and a faked rest alert`() = runComposeUiTest {
        val clock = SetClock(at)
        assertEquals(at, clock.now())
        clock.advance(90.seconds)
        assertEquals(at + 90.seconds, clock.now())
        clock.set(at)
        assertEquals(at, clock.now())

        // Every state of the phone is one the fake can be in; ask shows the question and ends in the answer
        for (state in RestAlertState.entries) assertEquals(state, FakeRestAlert(state).state())
        val alert = FakeRestAlert(RestAlertState.NotAsked, answerToAsk = RestAlertState.Refused)
        assertEquals(RestAlertState.Refused, alert.ask())
        assertEquals(1, alert.asked)
        assertEquals(RestAlertState.Refused, alert.state())

        // Refused or not available: asked to schedule, nothing is scheduled
        alert.schedule(at + 60.seconds, "Barbell Row")
        assertNull(alert.scheduled)
        assertEquals(1, alert.scheduleCalls.size)

        // Allowed: scheduled, replaced by the next one, shown at its end moment and removed by cancel
        alert.state = RestAlertState.Allowed
        alert.schedule(at + 60.seconds, "Barbell Row")
        alert.schedule(at + 180.seconds, "Back Squat")
        assertEquals(ScheduledAlert(at + 180.seconds, "Back Squat"), alert.scheduled)
        alert.showDue(at + 60.seconds)
        assertTrue(alert.shown.isEmpty())
        alert.showDue(at + 180.seconds)
        assertEquals(listOf(ScheduledAlert(at + 180.seconds, "Back Squat")), alert.shown)
        assertNull(alert.scheduled)
        alert.cancel()
        assertEquals(1, alert.cancelled)
        assertTrue(alert.shown.isEmpty())
        assertEquals(1, alert.everShown.size)
        alert.vibrate()
        alert.openSettings()
        assertEquals(1, alert.vibrations)
        assertEquals(1, alert.settingsOpened)
        alert.state = RestAlertState.AllowedMaybeLate
        alert.schedule(at + 15.seconds, "Barbell Row")
        assertEquals(at + 15.seconds, alert.scheduled?.endsAt)
    }

    @Test
    fun `harness smoke test a second device with stores of its own, and the app closed and opened on the same stores`() = runComposeUiTest {
        val api = DraftApi()
        val app = RestartableApp(this)
        val phone = app.onDevice
        val clock = SetClock(at)

        app.openAndLogIn(DraftUsers.cognito(), api.client(DraftUsers.FIRST_ID), clock = clock)
        app.timers.write(DraftUsers.FIRST_ID, UserTimer(rest = null, settings = api.rest.settings(DraftUsers.FIRST_ID)))
        app.close()

        // Opened again: a new composition on the same stores
        val cognito = DraftUsers.cognito()
        app.openAndLogIn(cognito, api.client(DraftUsers.FIRST_ID), clock = clock)
        assertEquals(SessionState.SignedIn(DraftUsers.FIRST_ID, DraftUsers.FIRST_EMAIL), cognito.session.value)
        assertEquals(false, app.timers.read(DraftUsers.FIRST_ID).settings?.timerOn)
        assertShownText("December 2026")
        scanAccessibility()
        app.close()

        // A second device: stores of its own, the same faked API
        val tablet = Device()
        app.switchTo(tablet)
        // Before the app opens on it: from then on the app keeps the server's settings on the device at once (ARCH-006 D-5, FLC-164).
        assertNull(app.timers.read(DraftUsers.FIRST_ID).settings)
        app.openAndLogIn(DraftUsers.cognito(), api.client(DraftUsers.FIRST_ID), clock = clock)
        assertTrue(phone.timers !== tablet.timers && phone.drafts !== tablet.drafts && phone.alert !== tablet.alert)
        app.close()
        app.switchTo(phone)
        assertEquals(false, app.timers.read(DraftUsers.FIRST_ID).settings?.timerOn)
    }

    @Test
    fun `harness smoke test drawing a row at steps of the clock counts its flashes, and live regions are read`() = runComposeUiTest {
        val clock = SetClock(at)
        setContent {
            var on by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                while (true) {
                    delay(250)
                    on = !on
                }
            }
            Box(Modifier.size(40.dp).background(if (on) Color.Red else Color.Blue).testTag("row"))
            BasicText("Rest over", Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
        }

        // A colour that changes every 250 ms, drawn every 250 ms for 2 seconds, changes at every step
        val frames = sampleAtSteps(clock, onNodeWithTag("row"), 250.milliseconds, 9)
        assertEquals(9, frames.size)
        assertEquals(8, frames.changes())
        assertEquals(at + 2.seconds, frames.last().at)

        // Drawn every 500 ms the same colour comes back every second frame: the steps decide what the count sees
        val slow = sampleAtSteps(clock, onNodeWithTag("row"), 500.milliseconds, 5)
        assertEquals(0, slow.changes())

        assertEquals(listOf(LiveRegionText(LiveRegionMode.Assertive, "Rest over")), liveRegions())
        clock.advance(1.minutes)
        assertEquals(at + 4.seconds + 1.minutes, clock.now())
    }

    @Test
    fun `harness smoke test a faked API that sets up no rest settings still answers them as predefined`() = runComposeUiTest {
        // The workout fake and the plain one (AppScreens, AuthScreens) answered an empty list to GET /rest-settings
        val answer = FakeWorkoutApi().client().getRestSettings()
        assertEquals(false, answer.timerOn)
        assertEquals(emptyMap(), answer.own)
        assertEquals(180, answer.predefined["barbell-bench-press"])
        assertEquals(60, answer.predefinedCustom)
    }
}
