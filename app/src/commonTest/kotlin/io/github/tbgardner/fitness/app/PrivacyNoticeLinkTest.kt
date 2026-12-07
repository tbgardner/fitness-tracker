package io.github.tbgardner.fitness.app

import io.github.tbgardner.fitness.app.auth.PRIVACY_NOTICE_VERSION
import io.github.tbgardner.fitness.app.auth.privacyNoticeUrl
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** FLC-009 (PLAN-001/TASK-33 Q-TASK-33-3 and Q-TASK-33-4): the version sent at sign-up and the link to the published notice. */
class PrivacyNoticeLinkTest {
    @Test
    fun signUpSendsThePublishedVersion() {
        assertEquals("2026-12-07", PRIVACY_NOTICE_VERSION)
    }

    @Test
    fun theLinkOpensPrivacyUnderTheWebAppAddress() {
        assertEquals("https://d1.cloudfront.net/privacy", privacyNoticeUrl("https://d1.cloudfront.net"))
        assertEquals("https://d1.cloudfront.net/privacy", privacyNoticeUrl(" https://d1.cloudfront.net/ "))
    }

    @Test
    fun withoutAWebAppAddressThereIsNoLink() {
        assertNull(privacyNoticeUrl(""))
        assertNull(privacyNoticeUrl("  "))
    }

    @Test
    fun theLinkTextDoesNotMatchTheCheckboxText() {
        assertFalse(ScreenLabels.READ_THE_NOTICE.contains("privacy notice", ignoreCase = true))
    }
}
