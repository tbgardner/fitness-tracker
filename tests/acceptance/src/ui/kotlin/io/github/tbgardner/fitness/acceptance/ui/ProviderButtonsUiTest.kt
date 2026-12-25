@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.AuthTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeCognitoClient
import io.github.tbgardner.fitness.acceptance.ui.support.FakeProviderApi
import io.github.tbgardner.fitness.acceptance.ui.support.NavigationTexts
import io.github.tbgardner.fitness.acceptance.ui.support.ProviderButton
import io.github.tbgardner.fitness.acceptance.ui.support.ProviderMessageKeys
import io.github.tbgardner.fitness.acceptance.ui.support.ProviderOutcome
import io.github.tbgardner.fitness.acceptance.ui.support.ProviderTexts
import io.github.tbgardner.fitness.acceptance.ui.support.ScreenText
import io.github.tbgardner.fitness.acceptance.ui.support.assertMessageKeyShown
import io.github.tbgardner.fitness.acceptance.ui.support.assertNoSignedInScreen
import io.github.tbgardner.fitness.acceptance.ui.support.assertPrivacyCheckboxHighlighted
import io.github.tbgardner.fitness.acceptance.ui.support.assertSignedIn
import io.github.tbgardner.fitness.acceptance.ui.support.assertTouchTargetsAtLeast48dp
import io.github.tbgardner.fitness.acceptance.ui.support.button
import io.github.tbgardner.fitness.acceptance.ui.support.click
import io.github.tbgardner.fitness.acceptance.ui.support.enter
import io.github.tbgardner.fitness.acceptance.ui.support.field
import io.github.tbgardner.fitness.acceptance.ui.support.logInAs
import io.github.tbgardner.fitness.acceptance.ui.support.messageText
import io.github.tbgardner.fitness.acceptance.ui.support.navigationEntrySelected
import io.github.tbgardner.fitness.acceptance.ui.support.pressProviderButton
import io.github.tbgardner.fitness.acceptance.ui.support.privacyCheckbox
import io.github.tbgardner.fitness.acceptance.ui.support.providerButton
import io.github.tbgardner.fitness.acceptance.ui.support.scanAccessibility
import io.github.tbgardner.fitness.acceptance.ui.support.startLoginScreen
import io.github.tbgardner.fitness.acceptance.ui.support.startSignUpScreen
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.SessionState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The buttons, messages and notice step of social sign-in (CP-004/US-2, US-4, US-5), on the shared screens with the API and the
 * provider client faked by their public results (TST-004 levels: ui). Android, iOS and web share this code, so one run covers the
 * three examples of TC-4.1.1 and TC-4.2.1. The accessibility scan runs in every `click` and `pressProviderButton`.
 */
class ProviderButtonsUiTest {
    @Test
    fun `tst_004_tc_2_3_1 a returning Google account that accepted the notice sees the calendar and no notice step`() = runComposeUiTest {
        // Given the Google provider account returning.google@example.com, which accepted the privacy notice
        val api = FakeProviderApi("returning.google@example.com", noticeAccepted = true)
        startLoginScreen(ProviderOutcome.Success, api)

        // When the user logs in with Google again
        pressProviderButton(ProviderButton.Google)
        waitForIdle()

        // Then the calendar is shown and the notice step is not shown
        assertSignedIn()
        assertTrue(navigationEntrySelected(NavigationTexts.CALENDAR), "the calendar is shown")
        assertNoticeStepShown(false)
    }

    @Test
    fun `tst_004_tc_4_1_1 the login screen has the Apple and Google buttons above the form and email login works`() = runComposeUiTest {
        // Given the login screen
        val cognito = FakeCognitoClient()
        startLoginScreen(ProviderOutcome.Success, FakeProviderApi("user@example.com"), cognito)

        // When it is shown
        // Then a button for Apple and a button for Google are above the email and password form
        assertButtonsAboveForm()
        assertTouchTargetsAtLeast48dp(ProviderTexts.CONTINUE_WITH_APPLE, ProviderTexts.CONTINUE_WITH_GOOGLE)
        scanAccessibility()

        // And when a user with a password account logs in with the email and password, login works as before
        logInAs("user@example.com", "Lift2026")
        assertEquals(listOf("user@example.com" to "Lift2026"), cognito.callsOf("signIn").map { it.email to it.password })
        assertSignedIn()
    }

    @Test
    fun `tst_004_tc_4_2_1 the sign-up screen has the Apple and Google buttons above the form and email sign-up works`() = runComposeUiTest {
        // Given the sign-up screen
        val cognito = FakeCognitoClient()
        cognito.confirmSignUpAndSignInResult = AuthResult.Success(AuthSuccess.SignedIn)
        startSignUpScreen(ProviderOutcome.Success, FakeProviderApi("new.user@example.com"), cognito)

        // When it is shown
        // Then a button for Apple and a button for Google are above the email and password form
        assertButtonsAboveForm()
        assertTouchTargetsAtLeast48dp(ProviderTexts.CONTINUE_WITH_APPLE, ProviderTexts.CONTINUE_WITH_GOOGLE)
        scanAccessibility()

        // And when a visitor signs up with the email and password and enters the 6-digit code, signing up works as before
        enter(AuthTexts.EMAIL, "new.user@example.com")
        enter(AuthTexts.PASSWORD, "Lift2026")
        privacyCheckbox().performClick()
        click(AuthTexts.SIGN_UP)
        enter(AuthTexts.CODE, "123456")
        click(ScreenText.VERIFY_BUTTON)
        assertEquals(1, cognito.callsOf("signUp").size, "the account was signed up")
        assertEquals("123456", cognito.callsOf("confirmSignUpAndSignIn").single().code, "the code was entered")
        assertSignedIn()
    }

    @Test
    fun `tst_004_tc_4_4_2 a provider sign-in that cannot open the provider page fails and nobody is logged in`() = runComposeUiTest {
        // Given a visitor on the sign-up screen with no network connection
        val cognito = FakeCognitoClient()
        startSignUpScreen(ProviderOutcome.Failed, FakeProviderApi("user@example.com"), cognito)

        // When they choose Apple, so the provider's page cannot be opened
        pressProviderButton(ProviderButton.Apple)
        waitForIdle()

        // Then they are back on the sign-up screen, a message says the sign-in failed, no account is created, nobody is logged in
        button(AuthTexts.SIGN_UP).assertExists("the sign-up screen is shown")
        providerButton(ProviderButton.Apple).assertExists("the sign-up screen is shown with its buttons")
        assertMessageKeyShown(ProviderMessageKeys.FAILED)
        assertEquals(0, cognito.callsOf("signUp").size, "no account is created")
        assertEquals(SessionState.SignedOut, cognito.session.value, "nobody is logged in")
        assertNoSignedInScreen()
    }

    @Test
    fun `tst_004_tc_4_6_1 a sign-up with the email of an account is refused and points to Log in, Forgot password and the buttons`() =
        runComposeUiTest {
            // Given a password account joined@example.com
            val cognito = FakeCognitoClient()
            cognito.signUpResult = AuthResult.Failure(AuthError.AccountExists)
            startSignUpScreen(api = FakeProviderApi("joined@example.com"), cognito = cognito)

            // When a visitor tries to sign up with joined@example.com and the password 'Another-Pass-2'
            enter(AuthTexts.EMAIL, "joined@example.com")
            enter(AuthTexts.PASSWORD, "Another-Pass-2")
            privacyCheckbox().performClick()
            click(AuthTexts.SIGN_UP)

            // Then no second account is created, and the visitor is offered "Log in" and "Forgot password"
            assertEquals(SessionState.SignedOut, cognito.session.value, "nobody is logged in")
            assertEquals(0, cognito.callsOf("confirmSignUpAndSignIn").size, "no second account is confirmed")
            assertMessageKeyShown(ProviderMessageKeys.ACCOUNT_EXISTS)
            button(AuthTexts.LOG_IN).assertExists("\"Log in\" is offered")
            button(AuthTexts.FORGOT_PASSWORD).assertExists("\"Forgot password\" is offered")

            // and is told that they can use the Apple and Google buttons
            val sentence = messageText(ProviderMessageKeys.ACCOUNT_EXISTS)
            assertTrue("Apple" in sentence && "Google" in sentence, "the message names the Apple and Google buttons: \"$sentence\"")
        }

    @Test
    fun `tst_004_tc_5_1_1 the notice step has the privacy-notice checkbox, its link and a way to continue`() = runComposeUiTest {
        // Given a new user after a first Google sign-in
        startAfterFirstGoogleSignIn(FakeProviderApi("new.provider1@example.com", noticeAccepted = false))

        // When the notice step is shown
        assertNoticeStepShown(true)

        // Then it has the privacy-notice checkbox with the same text and link as the sign-up form, and a way to continue
        privacyCheckbox().assertExists("the checkbox is shown")
        onNode(hasText(ProviderTexts.ACCEPT_PRIVACY_NOTICE) or hasContentDescription(ProviderTexts.ACCEPT_PRIVACY_NOTICE))
            .assertExists("the checkbox has the text of the sign-up form")
        onNode(hasText(ProviderTexts.READ_THE_NOTICE)).assertExists("the link of the sign-up form is shown")
        button(ProviderTexts.CONTINUE).assertExists("a way to continue is shown")
        scanAccessibility()
    }

    @Test
    fun `tst_004_tc_5_2_1 continuing the notice step without the box ticked is refused and the checkbox is highlighted`() =
        runComposeUiTest {
            // Given the notice step of a new provider account, with the box unchecked
            val api = FakeProviderApi("new.provider1@example.com", noticeAccepted = false)
            startAfterFirstGoogleSignIn(api)
            assertNoticeStepShown(true)

            // When the user continues
            click(ProviderTexts.CONTINUE)

            // Then they do not continue, the checkbox is highlighted, and the account cannot be used
            assertNoticeStepShown(true)
            assertPrivacyCheckboxHighlighted()
            assertEquals(0, api.acceptedVersions.size, "the notice is not accepted")
            assertTrue(!navigationEntrySelected(NavigationTexts.CALENDAR), "the calendar is not shown")
        }

    /** The login screen, the Google button pressed for a new account whose notice is not accepted: the notice step follows. */
    private suspend fun androidx.compose.ui.test.ComposeUiTest.startAfterFirstGoogleSignIn(api: FakeProviderApi) {
        startLoginScreen(ProviderOutcome.NoticeRequired, api)
        pressProviderButton(ProviderButton.Google)
        waitForIdle()
    }

    /** The buttons "Continue with Apple" and "Continue with Google" are above "Email" and "Password", with "or" between. */
    private fun androidx.compose.ui.test.ComposeUiTest.assertButtonsAboveForm() {
        val apple = providerButton(ProviderButton.Apple).bottom()
        val google = providerButton(ProviderButton.Google).bottom()
        val email = field(AuthTexts.EMAIL).top()
        val password = field(AuthTexts.PASSWORD).top()
        assertTrue(apple <= email && apple <= password, "the Apple button is above the form")
        assertTrue(google <= email && google <= password, "the Google button is above the form")
    }

    private fun androidx.compose.ui.test.ComposeUiTest.assertNoticeStepShown(shown: Boolean) {
        val heading = onAllNodes(hasText(ProviderTexts.ONE_MORE_STEP)).fetchSemanticsNodes().isNotEmpty()
        assertEquals(shown, heading, "the notice step (\"${ProviderTexts.ONE_MORE_STEP}\") is ${if (shown) "" else "not "}shown")
    }

    private fun SemanticsNodeInteraction.top() = getBoundsInRoot().top.value
    private fun SemanticsNodeInteraction.bottom() = getBoundsInRoot().bottom.value
}
