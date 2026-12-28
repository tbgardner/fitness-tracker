package io.github.tbgardner.fitness.acceptance.e2eprod

import io.github.tbgardner.fitness.acceptance.e2eprod.support.ProdAddresses
import io.github.tbgardner.fitness.acceptance.e2eprod.support.ProdDriver
import io.github.tbgardner.fitness.acceptance.e2eprod.support.ProdResponse
import io.github.tbgardner.fitness.acceptance.e2eprod.support.ProdTarget
import io.github.tbgardner.fitness.acceptance.e2eprod.support.StandInTarget
import io.github.tbgardner.fitness.acceptance.e2eprod.support.prodBrowser
import io.github.tbgardner.fitness.acceptance.e2eprod.support.servesWebApp
import org.junit.Test
import java.net.URI
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The e2e-prod cases of PLAN-003/TASK-11 (TST-003): the prod addresses after a prod deployment. Read-only: GET requests and a
 * headless browser, no account, no sign-in, no data. Against the stand-in (pull requests) they run on the faked redirects; against
 * the live addresses (acceptance.prodTarget=live) they are the post-deployment proof.
 *
 * TC-1.1.1 has the examples Chrome, Safari, Firefox and Edge: the release matrix runs this test once per browser through
 * acceptance.browser (chromium, webkit, firefox, msedge); the post-deployment run uses Chromium.
 */
class ProdAddressesE2eProdTest {
    private val target: ProdTarget get() = ProdTarget.current

    private fun normal(url: String) = url.removeSuffix("/").replace("/?", "?")

    private fun hostOf(url: String) = URI(url).host

    /** True when [body] is the web app, recognised by its login button or its entry script `src=app.js`, not by any script (the home page has an inline one). */
    private fun isWebApp(body: String) = servesWebApp(body)

    /** The hops of [url] for a plain-HTTP or www address: every answer from a host other than the bare address. */
    private fun hopsFrom(url: String): List<ProdResponse> = ProdDriver.follow(url)

    /** Opens [url] in the browser. The stand-in's browser can only reach its HTTPS port, so a plain-HTTP address enters by its redirect. */
    private fun browserEntry(url: String): String = if (target is StandInTarget && url.startsWith("http://")) {
        val first = ProdDriver.get(url)
        assertTrue(first.isRedirect, "the http address answers a redirect: $url")
        URI(url).resolve(assertNotNull(first.location)).toString()
    } else {
        url
    }

    private fun assertRedirectedTo(url: String, expected: String, caseId: String) {
        val hops = hopsFrom(url)
        assertTrue(hops.dropLast(1).all { it.isRedirect }, "every answer before the last one is a redirect: ${hops.map { it.status }}")
        val last = hops.last()
        assertEquals(normal(expected), normal(last.url), "the redirects lead to $expected from $url")
        hops.filter { hostOf(it.url) == ProdAddresses.WWW_HOST }.forEach {
            assertTrue(it.isRedirect && !isWebApp(it.body), "nothing of the web app is served at the www address: ${it.url} ${it.status}")
        }
        // no certificate error: the handshake with the https hosts passed the trust and the host name
        hops.filter { it.url.startsWith("https://") }.forEach {
            val host = hostOf(it.url)
            assertTrue(assertNotNull(it.certificate).covers(host), "the certificate is valid now and names $host")
        }
        prodBrowser(caseId) { page ->
            page.open(browserEntry(url))
            assertEquals(normal(expected), normal(page.address()), "the browser ends at $expected")
            page.screenshot("redirect-${hostOf(url)}-${URI(url).scheme}")
        }
    }

    @Test
    fun `tst_003_tc_1_1_1 the web address shows the login screen over a valid certificate`() {
        val certificate = ProdDriver.certificate(ProdAddresses.WEB_HOST)
        assertTrue(certificate.covers(ProdAddresses.WEB_HOST), "the certificate is valid now and names ${ProdAddresses.WEB_HOST}")
        prodBrowser("TC-1.1.1") { page ->
            page.open(ProdAddresses.WEB) // a certificate error fails the navigation
            assertTrue(page.seesLoginScreen(), "the web app's login screen is shown")
            assertEquals(normal(ProdAddresses.WEB), normal(page.address()), "the address stays on ${ProdAddresses.WEB_HOST}")
            page.screenshot("login-screen")
        }
    }

    @Test
    fun `tst_003_tc_1_2_1 plain http to the web address redirects to https and serves no page`() {
        val first = ProdDriver.get(ProdAddresses.WEB_HTTP)
        assertTrue(first.isRedirect, "the http address answers a redirect, not ${first.status}")
        assertTrue(!isWebApp(first.body), "no page or file of the web app is served in the HTTP response")
        val location = assertNotNull(first.location, "the redirect has a Location")
        assertEquals(normal(ProdAddresses.WEB), normal(location), "the redirect leads to ${ProdAddresses.WEB}")
        prodBrowser("TC-1.2.1") { page ->
            page.open(browserEntry(ProdAddresses.WEB_HTTP))
            assertEquals(normal(ProdAddresses.WEB), normal(page.address()), "the browser ends at ${ProdAddresses.WEB}")
            page.screenshot("redirected")
        }
    }

    @Test
    fun `tst_003_tc_1_4_1 www redirects to the web address and serves nothing of the web app`() {
        for (address in listOf("https://www.fiare.app", "http://www.fiare.app")) {
            assertRedirectedTo(address, ProdAddresses.WEB, "TC-1.4.1")
        }
    }

    @Test
    fun `tst_003_tc_1_5_1 www redirects keep the path and the query`() {
        val expected = "https://fiare.app/privacy?from=link"
        for (address in listOf("https://www.fiare.app/privacy?from=link", "http://www.fiare.app/privacy?from=link")) {
            assertRedirectedTo(address, expected, "TST-003 TC-1.5.1")
        }
    }

    @Test
    fun `tst_003_tc_2_1_1 the privacy notice is shown over https with a valid certificate`() {
        val response = ProdDriver.get(ProdAddresses.PRIVACY)
        assertEquals(200, response.status, "the privacy address is answered over HTTPS")
        assertTrue(assertNotNull(response.certificate).covers(ProdAddresses.WEB_HOST), "the certificate is valid now and names fiare.app")
        prodBrowser("TC-2.1.1") { page ->
            page.open(ProdAddresses.PRIVACY)
            assertTrue(page.seesHeading("Privacy notice"), "the privacy notice is shown")
            assertTrue(page.address().startsWith("https://"), "the notice is shown over HTTPS: ${page.address()}")
            page.screenshot("privacy")
        }
    }

    @Test
    fun `tst_003_tc_2_1_2 plain http to the privacy address does not serve the notice`() {
        val response = ProdDriver.get("http://fiare.app/privacy")
        assertTrue(response.isRedirect, "plain HTTP is answered by a redirect, not ${response.status}")
        assertTrue("Privacy notice" !in response.body, "no text of the privacy notice is served in an HTTP response")
        assertTrue(
            assertNotNull(response.location).startsWith("https://"),
            "the redirect leads to https: ${response.location}",
        )
    }

    @Test
    fun `tst_003_tc_7_1_2 a plain http request to the API address is not served`() {
        // A refused connection, a reset or a timeout is "not served"; a host that does not resolve is a failure (UnknownHostException).
        val response = ProdDriver.tryGet("http://${ProdAddresses.API_HOST}/") ?: return
        assertTrue(response.status !in 200..299, "no successful response is returned over plain HTTP, got ${response.status}")
    }
}
