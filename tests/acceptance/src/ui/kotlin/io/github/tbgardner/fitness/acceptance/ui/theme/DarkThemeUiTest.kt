@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.theme

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.AuthTexts
import io.github.tbgardner.fitness.acceptance.ui.support.DeviceAppearance
import io.github.tbgardner.fitness.acceptance.ui.support.FakeCognitoClient
import io.github.tbgardner.fitness.acceptance.ui.support.FakeHistoryApi
import io.github.tbgardner.fitness.acceptance.ui.support.FixedTime
import io.github.tbgardner.fitness.acceptance.ui.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.ui.support.WindowWidth
import io.github.tbgardner.fitness.acceptance.ui.support.assertDarkTheme
import io.github.tbgardner.fitness.acceptance.ui.support.assertShownText
import io.github.tbgardner.fitness.acceptance.ui.support.loadAppMessages
import io.github.tbgardner.fitness.acceptance.ui.support.logInAs
import io.github.tbgardner.fitness.acceptance.ui.support.setAppContent
import io.github.tbgardner.fitness.acceptance.ui.support.shown
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/** The dark theme with a light device setting (SPEC-002/US-1.AC-2), on the shared screens with the clients faked (TST-002 ui). */
@OptIn(ExperimentalTime::class)
class DarkThemeUiTest {
    // The case's given has two configurations; the browser is the run with the web entry point's allowWide flag (D-4)
    @Test
    fun `tst_002_tc_1_2_1 login and calendar are shown in the dark theme on a phone set to a light appearance`() =
        darkWithLightSetting(WindowWidth.PHONE, allowWide = false)

    @Test
    fun `tst_002_tc_1_2_1 login and calendar are shown in the dark theme in a browser set to a light appearance`() =
        darkWithLightSetting(WindowWidth.WIDER, allowWide = true)

    private fun darkWithLightSetting(widthDp: Int, allowWide: Boolean) = runComposeUiTest {
        // Given the device is set to a light appearance
        loadAppMessages()
        val cognito = FakeCognitoClient()
        setAppContent(
            cognito,
            FakeHistoryApi().client(),
            widthDp = widthDp,
            allowWide = allowWide,
            clock = FixedTime.clock(FixedTime.noonOf(FixedTime.TODAY)),
            timeZone = FixedTime.UTC_PLUS_2,
            appearance = DeviceAppearance.Light,
        )

        // When the user opens Login
        assertTrue(shown(AuthTexts.LOG_IN), "Login is shown")

        // Then it is shown in the dark theme
        assertDarkTheme("Login")

        // When they log in and Calendar is shown
        logInAs("user@example.com", "Lift2026")
        assertShownText(HistoryTexts.CALENDAR)

        // Then Calendar is shown in the dark theme too
        assertDarkTheme("Calendar", barAtEdge = true)
    }
}
