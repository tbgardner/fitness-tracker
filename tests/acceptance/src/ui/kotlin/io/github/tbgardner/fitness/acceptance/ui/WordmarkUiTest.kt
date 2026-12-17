@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.AuthTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeCognitoClient
import io.github.tbgardner.fitness.acceptance.ui.support.WindowWidth
import io.github.tbgardner.fitness.acceptance.ui.support.assertWordmarkOnTopOfRail
import io.github.tbgardner.fitness.acceptance.ui.support.assertWordmarkShown
import io.github.tbgardner.fitness.acceptance.ui.support.chooseVerifyYourEmail
import io.github.tbgardner.fitness.acceptance.ui.support.click
import io.github.tbgardner.fitness.acceptance.ui.support.scanAccessibility
import io.github.tbgardner.fitness.acceptance.ui.support.startApp
import io.github.tbgardner.fitness.acceptance.ui.support.startSignedIn
import kotlin.test.Test
import kotlin.time.ExperimentalTime

/**
 * The Liftbook wordmark (SPEC-002/US-8) on the screens UXD-002 §4 names, on the shared screens with the clients faked (TST-002 ui).
 * One test per screen, each named after its case. "In direction A's look" of TC-8.1.1 is the PM's manual sign-off (TC-1.1.1);
 * the test asserts the wordmark is shown on each screen the UX design names.
 */
class WordmarkUiTest {
    // ---- TC-8.1.1: the wordmark is shown on each screen the UX design names ----

    @Test
    fun `tst_002_tc_8_1_1 the wordmark is shown on Log in`() = runComposeUiTest {
        // Given the approved UX design, which names Log in; When the user opens Log in
        val api = startApp(FakeCognitoClient())
        // Then the wordmark is shown
        assertWordmarkShown("Log in")
        scanAccessibility()
        api.close()
    }

    @Test
    fun `tst_002_tc_8_1_1 the wordmark is shown on Sign up`() = runComposeUiTest {
        val api = startApp(FakeCognitoClient())
        click(AuthTexts.SIGN_UP)
        assertWordmarkShown("Sign up")
        api.close()
    }

    @Test
    fun `tst_002_tc_8_1_1 the wordmark is shown on Verify your email`() = runComposeUiTest {
        val api = startApp(FakeCognitoClient())
        chooseVerifyYourEmail()
        assertWordmarkShown("Verify your email")
        api.close()
    }

    @Test
    fun `tst_002_tc_8_1_1 the wordmark is shown on Password reset`() = runComposeUiTest {
        val api = startApp(FakeCognitoClient())
        click(AuthTexts.FORGOT_PASSWORD)
        assertWordmarkShown("Password reset")
        api.close()
    }

    @Test
    fun `tst_002_tc_8_1_1 the wordmark is shown on top of the rail of the wide layout`() = runComposeUiTest {
        // Given a logged-in user in a web window of 1024 dp (wide layout)
        startSignedIn(WindowWidth.WIDE, allowWide = true)
        // Then the wordmark is on top of the rail
        assertWordmarkOnTopOfRail()
        scanAccessibility()
    }

    // ---- TC-8.2.1: the wordmark has the text alternative "Liftbook" (found by that label on each screen that shows it) ----

    @Test
    fun `tst_002_tc_8_2_1 the wordmark on Log in has the text alternative Liftbook`() = runComposeUiTest {
        val api = startApp(FakeCognitoClient())
        assertWordmarkShown("Log in")
        api.close()
    }

    @Test
    fun `tst_002_tc_8_2_1 the wordmark on Sign up has the text alternative Liftbook`() = runComposeUiTest {
        val api = startApp(FakeCognitoClient())
        click(AuthTexts.SIGN_UP)
        assertWordmarkShown("Sign up")
        api.close()
    }

    @Test
    fun `tst_002_tc_8_2_1 the wordmark on Verify your email has the text alternative Liftbook`() = runComposeUiTest {
        val api = startApp(FakeCognitoClient())
        chooseVerifyYourEmail()
        assertWordmarkShown("Verify your email")
        api.close()
    }

    @Test
    fun `tst_002_tc_8_2_1 the wordmark on Password reset has the text alternative Liftbook`() = runComposeUiTest {
        val api = startApp(FakeCognitoClient())
        click(AuthTexts.FORGOT_PASSWORD)
        assertWordmarkShown("Password reset")
        api.close()
    }

    @Test
    fun `tst_002_tc_8_2_1 the wordmark on the rail has the text alternative Liftbook`() = runComposeUiTest {
        startSignedIn(WindowWidth.WIDE, allowWide = true)
        assertWordmarkShown("the rail")
    }
}
