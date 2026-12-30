package io.github.tbgardner.fitness.acceptance.e2eprod

import io.github.tbgardner.fitness.acceptance.e2eprod.support.PrivacyNotice
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Smoke tests of the e2e-prod harness for PLAN-006 (PLAN-006/TASK-7, no case id): the text and the version of the privacy notice
 * are read from the prod address (on a pull request, from the local stand-in, which serves the repository's page). They assert
 * nothing of what this change adds to the notice. No account, no sign-in, no data (CP-003/NFR-6).
 */
class ProdPrivacyNoticeSmokeE2eProdTest {
    @Test
    fun `smoke the harness reads the text and the version of the privacy notice from the prod address`() {
        val notice = PrivacyNotice.read()

        assertTrue("Privacy notice" in notice.text, "the text of the notice is read")
        val version = assertNotNull(notice.version, "the notice has a version")
        assertTrue(Regex("\\d{4}-\\d{2}-\\d{2}").matches(version), "the version is a date: $version")
        assertEquals(version, notice.versionLine, "the version line of the page is the version of its meta tag")
    }

    @Test
    fun `smoke the harness reads a page given as text without its comments, scripts and tags`() {
        val notice = PrivacyNotice.parse(
            "<!-- <meta name=\"privacy-notice-version\" content=\"1999-01-01\"> -->\n" +
                "<meta name=\"privacy-notice-version\" content=\"2030-02-03\">\n" +
                "<h1>Privacy notice</h1><p>Version 2030-02-03</p><script>var hidden = 1;</script><p>The <b>time</b> of a set.</p>",
        )

        assertEquals("2030-02-03", notice.version)
        assertEquals("2030-02-03", notice.versionLine)
        assertEquals("Privacy notice Version 2030-02-03 The time of a set.", notice.text.replace("  ", " "))
        assertNull(PrivacyNotice.parse("<p>no version</p>").version)
    }
}
