@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.AuthTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeCognitoClient
import io.github.tbgardner.fitness.acceptance.ui.support.NavigationTexts
import io.github.tbgardner.fitness.acceptance.ui.support.ProdBuild
import io.github.tbgardner.fitness.acceptance.ui.support.assertSignedIn
import io.github.tbgardner.fitness.acceptance.ui.support.click
import io.github.tbgardner.fitness.acceptance.ui.support.fillSignUp
import io.github.tbgardner.fitness.acceptance.ui.support.logInAs
import io.github.tbgardner.fitness.acceptance.ui.support.navigationEntrySelected
import io.github.tbgardner.fitness.acceptance.ui.support.openSignUp
import io.github.tbgardner.fitness.acceptance.ui.support.readNoticeLinkTarget
import io.github.tbgardner.fitness.acceptance.ui.support.startProdApp
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The privacy-notice link and the notice version (CP-003/US-2.AC-2, US-3.AC-4, AC-5), on the shared screens with faked clients,
 * built with the prod configuration (TST-003 levels: ui). Android, iOS and web share this code, so one run covers the three
 * examples of TC-2.2.1 and TC-3.4.1 (TST-003 ui).
 */
class PrivacyNoticeUiTest {
    @Test
    fun `tst_003_tc_2_2_1 the privacy-notice link of a prod build opens the prod notice address`() = runComposeUiTest {
        // Given a prod build of the app, on the sign-up screen
        val cognito = FakeCognitoClient()
        val (api, links) = startProdApp(cognito)
        openSignUp()

        // When the user opens the privacy-notice link
        val target = readNoticeLinkTarget(links)

        // Then the browser opens https://fiare.app/privacy
        assertEquals("https://fiare.app/privacy", target, "the link target")
        assertEquals(ProdBuild.PRIVACY_NOTICE_URL, target, "the link target is the build's web address plus /privacy")
        api.close()
    }

    @Test
    fun `tst_003_tc_3_4_1 a sign-up stores the version date the privacy notice carries after the contact change`() = runComposeUiTest {
        // Given the version date the notice had before the contact change (a constant: the date the notice carries today)
        val cognito = FakeCognitoClient()
        val (api, links) = startProdApp(cognito)
        openSignUp()

        // When a visitor opens the privacy notice from the sign-up screen, accepts it and signs up with a new account
        readNoticeLinkTarget(links)
        fillSignUp("new.user@example.com", "Lift2026", acceptPrivacyNotice = true)
        click(AuthTexts.SIGN_UP)

        // Then the version the sign-up sends is a date later than the one before the contact change, and the new account
        // stores that same date. The sign-up sends the app's PRIVACY_NOTICE_VERSION (internal to :app, so read through what it
        // sends). This test does not read the page: that the page carries the same date is proven once, by the infra test
        // (PLAN-003 v2, ARCH-003/D-8; TASK-27 updates it).
        val sent = cognito.privacyNoticeVersionsSent().single()
        val sentDate = LocalDate.parse(sent)
        assertTrue(
            sentDate > LocalDate.parse(VERSION_BEFORE_CONTACT_CHANGE),
            "the version $sent is later than $VERSION_BEFORE_CONTACT_CHANGE",
        )
        assertEquals(sent, cognito.storedPrivacyNoticeVersion("new.user@example.com"), "the new account stores that same date")
        api.close()
    }

    @Test
    fun `tst_003_tc_3_5_1 login with an older stored version shows the Calendar and no request to accept the notice`() = runComposeUiTest {
        // Given a verified account that accepted the privacy notice before the contact change
        val cognito = FakeCognitoClient()
        cognito.setStoredPrivacyNoticeVersion("verified.user@example.com", VERSION_BEFORE_CONTACT_CHANGE)
        val (api, _) = startProdApp(cognito)

        // When its user logs in after the change
        logInAs("verified.user@example.com", "Lift2026")

        // Then the Calendar is shown without any request to accept the privacy notice
        assertSignedIn()
        assertTrue(navigationEntrySelected(NavigationTexts.CALENDAR), "the Calendar is shown")
        assertEquals(
            0,
            onAllNodes(
                hasText(AuthTexts.PRIVACY_NOTICE, substring = true, ignoreCase = true) or
                    hasContentDescription(AuthTexts.PRIVACY_NOTICE, substring = true, ignoreCase = true),
            )
                .fetchSemanticsNodes().size,
            "no request to accept the privacy notice is shown",
        )

        // And the account keeps the version date it accepted
        assertEquals(VERSION_BEFORE_CONTACT_CHANGE, cognito.storedPrivacyNoticeVersion("verified.user@example.com"), "the stored version")
        api.close()
    }

    private companion object {
        /** The version date of the notice before the contact change: the date it carries today (TST-003 test_data). */
        const val VERSION_BEFORE_CONTACT_CHANGE = "2026-12-07"
    }
}
