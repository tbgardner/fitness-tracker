package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper
import io.github.tbgardner.fitness.acceptance.helper.ProviderAccounts
import io.github.tbgardner.fitness.acceptance.helper.StandInProvider
import kotlinx.coroutines.runBlocking
import org.junit.ClassRule
import org.junit.Test
import kotlin.test.assertFalse

/**
 * The Android row of the cases of an app installed before BRF-007 and not updated (TST-007 e2e; CP-007/US-5.AC-3): the app of the
 * commit before the move, built with the dev settings (PLAN-007/TASK-19), signs in with Apple and Google after the change is deployed
 * and opens the privacy-notice link. The class uses the stand-in's fixed provider accounts, so it runs one after another with the
 * other provider tests, in the same module. The iOS rows are confirmed by the PM's demo (FLC-034).
 */
class EarlierAppBlackboxE2eTest {
    private fun accessCode() = runBlocking { AcceptanceHelper().testProviderAccessCode() }

    private fun signInWithEarlierApp(provider: StandInProvider) {
        // Given the Android app installed before this change and not updated, and a <provider> account that has accepted the notice
        val account = if (provider == StandInProvider.APPLE) ProviderAccounts.returningApple else ProviderAccounts.returningGoogle
        val app = BlackboxApp()
        app.openFromLauncher()
        app.assertLoginScreenShown()

        // When the user signs in with <provider> after the change is deployed
        app.signInWithProvider(account, accessCode())
        // (a case that reset the account's notice leaves the notice step before the calendar)
        if (app.noticeStepOrSignedIn(ProviderTexts.ONE_MORE_STEP)) app.acceptNotice()

        // Then the calendar is shown in the app
        app.assertLoggedIn()
        app.see(ProviderTexts.CALENDAR)
        app.screenshot("TC-5.3.1", "${provider.label.lowercase()}-calendar")
    }

    @Test
    fun tst_007_tc_5_3_1_anEarlierAppSignsInWithApple_onAndroid() = signInWithEarlierApp(StandInProvider.APPLE)

    @Test
    fun tst_007_tc_5_3_1_anEarlierAppSignsInWithGoogle_onAndroid() = signInWithEarlierApp(StandInProvider.GOOGLE)

    @Test
    fun tst_007_tc_5_3_2_anEarlierAppOpensThePrivacyNoticeFromItsSignUpScreen_onAndroid() {
        // Given the Android app installed before this change and not updated, on its sign-up screen
        val app = BlackboxApp()
        app.openFromLauncher()
        app.openSignUpScreen()
        app.screenshot("TC-5.3.2", "sign-up-screen")

        // When the user opens the privacy-notice link after the change is deployed
        app.press(READ_THE_NOTICE)
        // (the emulator's browser can ask its first-run questions before the page)
        FIRST_RUN.filter { app.isShown(it) }.forEach { app.press(it) }

        // Then the privacy notice is shown, not the home page and not the login screen
        app.see(PRIVACY_NOTICE_HEADING)
        assertFalse(app.isShown(HOME_PAGE_BUTTON), "the home page is not shown")
        assertFalse(app.isShown(ScreenText.LOG_IN), "the login screen is not shown")
        app.screenshot("TC-5.3.2", "privacy-notice")
    }

    companion object {
        /** The link of the sign-up screen (ScreenLabels.READ_THE_NOTICE) and the heading of web/privacy/privacy.html. */
        private const val READ_THE_NOTICE = "Read the notice"
        private const val PRIVACY_NOTICE_HEADING = "Privacy notice"

        /** The home page's only button (ARCH-007 §3.2). */
        private const val HOME_PAGE_BUTTON = "Get started"
        private val FIRST_RUN = listOf("Use without an account", "No thanks", "No, thanks", "Accept & continue", "Got it")

        /** The earlier app is in place for the tests of this class only. */
        @get:ClassRule
        @JvmStatic
        val earlierApp = EarlierAppRule()
    }
}
