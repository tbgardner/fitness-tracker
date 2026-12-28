package io.github.tbgardner.fitness.acceptance.e2e

import com.microsoft.playwright.PlaywrightException
import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.acceptance.e2e.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.e2e.support.Visitor
import io.github.tbgardner.fitness.acceptance.e2e.support.dayCellOf
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.logWorkout
import io.github.tbgardner.fitness.acceptance.e2e.support.plainRequest
import io.github.tbgardner.fitness.acceptance.e2e.support.requestLog
import io.github.tbgardner.fitness.acceptance.e2e.support.seeDotInside
import io.github.tbgardner.fitness.acceptance.e2e.support.today
import org.junit.Test
import java.net.InetAddress
import java.net.URI
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/*
 * The custom-domain cases of TST-003 (CP-003/US-1, US-6, US-7) on the web app deployed to dev, run in the post-deployment job.
 * The tests of TC-1.3.1, TC-6.1.1, TC-6.1.2 and TC-6.2.1 are retired (CP-007/US-3.AC-2, AC-6, AC-7).
 * The addresses are the ones of ARCH-003 §3.1: web host dev.fiare.app, API host api.dev.fiare.app (prod API: api.fiare.app).
 */
private const val DEV_WEB = "https://dev.fiare.app"
private const val DEV_API_HOST = "api.dev.fiare.app"
private const val PROD_API_HOST = "api.fiare.app"

class CustomDomainE2eTest {
    @Test
    fun `tst_003_tc_7_2_1 web the dev web app sends every API request to the dev API address over HTTPS and shows the workout`() =
        e2eTest("TST-003-TC-7.2.1-web") { accounts, newVisitor ->
            // Given the dev build of the web app, and a verified dev user
            val email = accounts.fixedEmail("lifter@example.com")
            val visitor = newVisitor("TST-003-TC-7.2.1-web")

            // When the user logs in, saves a workout dated today with Back Squat 5 × 100 kg and opens the Calendar
            visitor.logInAsFixed(accounts, email, "Lift2026")
            visitor.logWorkout("Back Squat", 5, "100", dateTime = null)
            val today = visitor.today()
            visitor.dayCellOf(today).first().waitFor()

            // Then every API request goes to the dev API address, on the domain and not the prod API address, over HTTPS
            val api = URI(DevStack.API_URL)
            assertEquals("https", api.scheme, "the dev API address is HTTPS: ${DevStack.API_URL}")
            assertEquals(DEV_API_HOST, api.host, "the dev API address is on the domain")
            assertTrue(api.host != PROD_API_HOST, "the dev API address is not the prod API address")
            val requests = visitor.requestLog()
            val apiRequests = requests.apiRequests()
            assertTrue(apiRequests.any { it.method != "OPTIONS" }, "the app made requests to ${DevStack.API_URL}")
            val toApiHost = requests.all().filter { it.host == DEV_API_HOST }
            assertTrue(toApiHost.all { it.url.startsWith("https://") }, "every request to $DEV_API_HOST is over HTTPS")
            val stray = requests.all().filter { it.host == PROD_API_HOST || it.host.contains("execute-api") }
            assertTrue(stray.isEmpty(), "no request goes to the prod API address or an execute-api address: ${stray.map { it.host }}")
            // and the workout is shown in the Calendar
            visitor.seeDotInside(today, HistoryTexts.LEGS_DOT)
            visitor.screenshot("calendar-with-workout")
        }

    @Test
    fun `tst_003_tc_7_2_2 plain HTTP to the dev API address is not served`() = e2eTest("TST-003-TC-7.2.2") { _, newVisitor ->
        // Given the dev API address (the name exists: a request that cannot even find the host proves nothing)
        val host = URI(DevStack.API_URL).host
        assertEquals(DEV_API_HOST, host, "the dev API address is on the domain: ${DevStack.API_URL}")
        assertResolves(host)

        // When a request is sent to it over plain HTTP
        // Then the request is not served: no successful response is returned
        listOf("http://$host", "http://$host/").forEach { assertNotServed(it) }
        newVisitor("TST-003-TC-7.2.2").screenshotOfAddress("http://$host", "http-request")
    }

    private fun assertResolves(host: String) {
        try {
            InetAddress.getByName(host)
        } catch (e: java.net.UnknownHostException) {
            fail("the address $host does not exist")
        }
    }

    /** A plain request that gets no successful response: an answer that is not 2xx, or no answer at all (the connection fails). */
    private fun assertNotServed(url: String) {
        val response = try {
            plainRequest(url)
        } catch (e: java.io.IOException) {
            return // no connection: nothing is served
        }
        assertFalse(response.status in 200..299, "$url is served over plain HTTP (status ${response.status})")
    }

    /** Saves a screenshot of what a browser shows for [url]: a page, a redirect's target or its error page. */
    private fun Visitor.screenshotOfAddress(url: String, what: String) {
        try {
            page.navigate(url)
        } catch (e: PlaywrightException) {
            // the browser's own error page is the evidence
        }
        screenshot(what)
    }
}
