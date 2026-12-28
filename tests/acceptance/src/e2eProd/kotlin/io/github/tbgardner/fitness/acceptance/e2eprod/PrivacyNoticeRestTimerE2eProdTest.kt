package io.github.tbgardner.fitness.acceptance.e2eprod

import io.github.tbgardner.fitness.acceptance.e2eprod.support.PrivacyNotice
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The e2e-prod case of the privacy notice (TST-006 TC-8.1.2, CP-006/US-8.AC-1): one read-only GET of https://fiare.app/privacy
 * after the prod deployment (on a pull request, the local stand-in serves the repository's page). No account, no sign-in, no data.
 */
class PrivacyNoticeRestTimerE2eProdTest {
    @Test
    fun `tst_006_tc_8_1_2 the notice at the prod address names the set times and the rest settings, with the new version date`() {
        // Given this change is in production, when anyone opens https://fiare.app/privacy
        val notice = PrivacyNotice.read()

        // Then the notice names the time at which each set was finished and the rest settings
        assertTrue("the time you finished each set" in notice.text, "the notice names the time each set was finished")
        assertTrue(
            "your rest settings (whether the rest timer is on and the rest times you chose)" in notice.text,
            "the notice names the rest settings",
        )

        // And it has the new version date: later than the notice of 2026-12-26, in its meta tag and in its "Version" line
        val version = assertNotNull(notice.version, "the notice has a version")
        assertTrue(Regex("\\d{4}-\\d{2}-\\d{2}").matches(version), "the version is a date: $version")
        assertTrue(version > PREVIOUS_VERSION, "the version $version is later than $PREVIOUS_VERSION")
        assertEquals(version, notice.versionLine, "the version line of the page is the version of its meta tag")
    }

    private companion object {
        /** The version date of the notice before this change (CP-006/US-8.AC-2). */
        const val PREVIOUS_VERSION = "2026-12-26"
    }
}
