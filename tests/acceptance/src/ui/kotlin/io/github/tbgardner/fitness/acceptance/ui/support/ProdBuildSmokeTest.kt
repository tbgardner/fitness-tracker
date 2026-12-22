@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Harness smoke test (PLAN-003/TASK-3; no case id): opens the sign-up screen built with the prod configuration, reads the target
 * of "Read the notice", signs up and reads the version sent and the version stored, the way TC-2.2.1, TC-3.4.1 and TC-3.5.1 will.
 */
class ProdBuildSmokeTest {
    @Test
    fun `harness smoke test prod link target, version sent and stored version`() = runComposeUiTest {
        val cognito = FakeCognitoClient()
        val (api, links) = startProdApp(cognito)
        fillSignUp("new.user@example.com", "Lift2026", acceptPrivacyNotice = true)

        // The link target: the build's web address plus /privacy
        assertEquals(ProdBuild.PRIVACY_NOTICE_URL, readNoticeLinkTarget(links), "the link target")

        // The version a sign-up sends, and the one stored for the account
        click(AuthTexts.SIGN_UP)
        val sent = cognito.privacyNoticeVersionsSent().single()
        assertEquals(sent, cognito.storedPrivacyNoticeVersion("new.user@example.com"), "the sign-up stores the version it sent")

        // A stored version can be set to an older one
        cognito.setStoredPrivacyNoticeVersion("old.user@example.com", "2026-01-01")
        assertEquals("2026-01-01", cognito.storedPrivacyNoticeVersion("old.user@example.com"), "the stored version set")
        api.close()
    }
}
