@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.workout_error_future_date
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.ExperimentalTime

/**
 * Harness smoke test (PLAN-002/TASK-2; no case id): opens Calendar at 1024 dp with the fixed clock at 2026-12-15, and reads the
 * window width, today and the signed-in check, the way the ui cases will run, against the app as it is.
 */
class HarnessSmokeTest {
    @Test
    fun `harness smoke test window width, fixed today and signed-in check`() = runComposeUiTest {
        getString(Res.string.workout_error_future_date) // the app's messages load asynchronously (see startHistoryApp)
        val cognito = FakeCognitoClient()
        val api = FakeHistoryApi()
        setAppContent(
            cognito,
            api.client(),
            widthDp = WindowWidth.WIDE,
            clock = FixedTime.clock(FixedTime.noonOf(FixedTime.TODAY)),
            timeZone = FixedTime.UTC_PLUS_2,
            appearance = DeviceAppearance.Light,
        )
        assertNotSignedIn()
        logInAs("user@example.com", "Lift2026")

        // Signed in: a navigation entry is shown; Calendar is the first screen
        assertSignedIn()
        scanAccessibility()
        assertEquals(WindowWidth.WIDE.dp, windowWidth(), "the window width the app is given")
        assertShownText("December 2026")
        dayCell(FixedTime.TODAY.toString()).assertExists("today's cell is found by its label prefix")

        // Sign out with the helper that passes on the unchanged and on the restyled app
        signOut()
        assertNotSignedIn()
    }
}
