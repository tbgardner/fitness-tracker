package io.github.tbgardner.fitness.acceptance.e2eprod

import io.github.tbgardner.fitness.acceptance.e2eprod.standin.ProdStandIn
import io.github.tbgardner.fitness.acceptance.e2eprod.support.ProdAddresses
import io.github.tbgardner.fitness.acceptance.e2eprod.support.ProdDriver
import io.github.tbgardner.fitness.acceptance.e2eprod.support.ProdTarget
import io.github.tbgardner.fitness.acceptance.e2eprod.support.StandInTarget
import io.github.tbgardner.fitness.acceptance.e2eprod.support.prodBrowser
import io.github.tbgardner.fitness.acceptance.e2eprod.support.servesWebApp
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Smoke test of the e2e-prod harness (PLAN-003/TASK-5, no case id), the way the e2e-prod cases will run: an HTTP address, its
 * redirect, the login screen in a headless browser, /privacy, and the certificate. On a pull request it runs against the local
 * stand-in; it asserts nothing about prod's behaviour beyond what the harness needs to prove it reaches the app. No account, no
 * sign-in, no data (CP-003/NFR-6).
 */
class ProdSmokeE2eProdTest {
    /**
     * The login screen is at the app's address, `/app/` (ARCH-007 §3.1). On the stand-in the smoke test runs its own stand-in in the
     * home-page layout, so it passes whatever layout the shared one has; against the live addresses it uses them.
     */
    @Test
    fun `smoke the harness follows an http redirect, opens the login screen and privacy and checks the certificate`() {
        if (ProdTarget.current is StandInTarget) {
            ProdStandIn(ProdStandIn.Layout.HOME_PAGE).use { smoke(StandInTarget(it)) }
        } else {
            smoke(ProdTarget.current)
        }
    }

    private fun smoke(target: ProdTarget) {
        val hops = ProdDriver.follow(ProdAddresses.WEB_HTTP, target = target)
        val redirect = hops.first()
        assertTrue(redirect.isRedirect, "the http address answers a redirect, not ${redirect.status}")
        assertTrue(!servesWebApp(redirect.body), "no web app is served over http")
        val location = assertNotNull(redirect.location, "the redirect has a Location")
        assertTrue(location.startsWith("https://"), "the redirect leads to https: $location")
        assertEquals(200, hops.last().status, "the redirect's target is answered")

        val certificate = ProdDriver.certificate(ProdAddresses.WEB_HOST, target)
        assertTrue(certificate.covers(ProdAddresses.WEB_HOST), "the certificate is valid now and names ${ProdAddresses.WEB_HOST}")

        prodBrowser("prod-smoke", target) { page ->
            page.open(ProdAddresses.APP)
            assertTrue(page.seesLoginScreen(), "the login screen is shown")
            page.screenshot("login-screen")
            page.open("${ProdAddresses.PRIVACY}?from=link")
            assertTrue(page.seesHeading("Privacy notice"), "the privacy notice is shown")
            page.screenshot("privacy")
        }
    }
}
