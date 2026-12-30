package io.github.tbgardner.fitness.acceptance.e2eprod

import io.github.tbgardner.fitness.acceptance.e2eprod.support.ProdAddresses
import io.github.tbgardner.fitness.acceptance.e2eprod.support.ProdDriver
import io.github.tbgardner.fitness.acceptance.e2eprod.support.ProdPage
import io.github.tbgardner.fitness.acceptance.e2eprod.support.ProdTarget
import io.github.tbgardner.fitness.acceptance.e2eprod.support.StandInTarget
import io.github.tbgardner.fitness.acceptance.e2eprod.support.prodBrowser
import org.junit.Test
import java.net.URI
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The e2e-prod cases of PLAN-007/TASK-21 (TST-007): the home page at the bare prod address, the web app at `/app`, and `/about` as
 * the same page. Read-only: GET requests and a headless browser, no account, no login, no data. Against the stand-in (pull requests)
 * they run on its home-page layout (`-Pacceptance.standinLayout=home-page`, ARCH-007 D-7); against the live addresses
 * (acceptance.prodTarget=live) they are the post-deployment proof. A browser here remembers no login: each run has a fresh context.
 */
class ProdHomePageE2eProdTest {
    private val target: ProdTarget get() = ProdTarget.current

    private fun normal(url: String) = url.removeSuffix("/").replace("/?", "?")

    /** Opens [url] in the browser. The stand-in's browser reaches only its HTTPS port, so a plain-HTTP address enters by its redirect. */
    private fun browserEntry(url: String): String = if (target is StandInTarget && url.startsWith("http://")) {
        val first = ProdDriver.get(url)
        assertTrue(first.isRedirect, "the http address answers a redirect: $url")
        URI(url).resolve(assertNotNull(first.location)).toString()
    } else {
        url
    }

    /** Every HTTPS host on the way from [url] presents a certificate that is valid now and names it (no certificate error). */
    private fun assertValidCertificates(url: String) {
        ProdDriver.follow(url).filter { it.url.startsWith("https://") }.forEach {
            val host = URI(it.url).host
            val certificate = assertNotNull(it.certificate, "a certificate from $host")
            assertTrue(certificate.covers(host), "the certificate is valid now and names $host")
        }
    }

    /** The home page is shown: its level-1 heading, and no "Log in" button of the web app's login screen. */
    private fun assertHomePage(page: ProdPage) {
        assertTrue(page.seesHeading(1), "the home page's heading is shown")
        assertTrue(!page.hasLoginButton(), "the login screen is not shown")
    }

    @Test
    fun `tst_007_tc_1_1_1 the bare address shows the home page, not the login screen, with a valid certificate`() {
        assertValidCertificates(ProdAddresses.WEB)
        prodBrowser("TST-007 TC-1.1.1") { page ->
            page.open(ProdAddresses.WEB)
            assertEquals(normal(ProdAddresses.WEB), normal(page.address()), "the browser stays at ${ProdAddresses.WEB}")
            assertHomePage(page)
            page.screenshot("home-page")
        }
    }

    @Test
    fun `tst_007_tc_1_1_2 http and www addresses end at the bare address with no certificate error and the home page`() {
        for (address in listOf("http://fiare.app", "https://www.fiare.app", "http://www.fiare.app")) {
            assertValidCertificates(address)
            prodBrowser("TST-007 TC-1.1.2") { page ->
                page.open(browserEntry(address))
                assertEquals(normal(ProdAddresses.WEB), normal(page.address()), "the browser ends at ${ProdAddresses.WEB} from $address")
                assertHomePage(page)
                page.screenshot("from-${URI(address).scheme}-${URI(address).host}")
            }
        }
    }

    @Test
    fun `tst_007_tc_3_1_1 the app address shows the login screen, not the home page`() {
        prodBrowser("TST-007 TC-3.1.1") { page ->
            page.open("${ProdAddresses.WEB}/app")
            assertTrue(page.seesLoginScreen(), "the login screen is shown")
            assertTrue(normal(page.address()).startsWith("${ProdAddresses.WEB}/app"), "the address is still the app's: ${page.address()}")
            assertTrue(page.snapshot().images.isEmpty(), "none of the home page's pictures is shown")
            page.screenshot("login-screen")
        }
    }

    @Test
    fun `tst_007_tc_3_4_1 the app address shows the login screen with or without a slash, over http and at www`() {
        for (address in listOf("https://fiare.app/app/", "http://fiare.app/app", "https://www.fiare.app/app")) {
            assertValidCertificates(address)
            prodBrowser("TST-007 TC-3.4.1") { page ->
                page.open(browserEntry(address))
                assertTrue(page.seesLoginScreen(), "the login screen is shown from $address")
                assertEquals(
                    normal("${ProdAddresses.WEB}/app"),
                    normal(page.address()),
                    "the browser ends at ${ProdAddresses.WEB}/app from $address",
                )
                page.screenshot("from-${URI(address).scheme}-${URI(address).host}")
            }
        }
    }

    @Test
    fun `tst_007_tc_6_1_2 the about page and the home page have the same text, pictures, links and Get started button`() {
        prodBrowser("TST-007 TC-6.1.2") { page ->
            page.open(ProdAddresses.WEB)
            assertHomePage(page)
            val home = page.snapshot()
            page.screenshot("home")
            page.open(ProdAddresses.ABOUT)
            assertEquals(normal(ProdAddresses.ABOUT), normal(page.address()), "/about does not lead to another address")
            assertHomePage(page)
            val about = page.snapshot()
            page.screenshot("about")

            assertEquals(3, home.images.size, "the home page has three app pictures")
            assertEquals(3, about.images.size, "/about has three app pictures")
            assertEquals(home.text, about.text, "the same text")
            assertEquals(home.images, about.images, "the same three app pictures, with the same text alternatives")
            assertEquals(home.links, about.links, "the same links")
            assertTrue(home.getStarted.isNotEmpty(), "the home page has a \"Get started\" button")
            assertEquals(home.getStarted, about.getStarted, "the same \"Get started\" button")
        }
    }
}
