package io.github.tbgardner.fitness.acceptance.e2e

import com.microsoft.playwright.PlaywrightException
import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.acceptance.e2e.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.e2e.support.Visitor
import io.github.tbgardner.fitness.acceptance.e2e.support.dayCellOf
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.logWorkout
import io.github.tbgardner.fitness.acceptance.e2e.support.pageAddress
import io.github.tbgardner.fitness.acceptance.e2e.support.plainRequest
import io.github.tbgardner.fitness.acceptance.e2e.support.requestLog
import io.github.tbgardner.fitness.acceptance.e2e.support.seeDotInside
import io.github.tbgardner.fitness.acceptance.e2e.support.showMonthOf
import io.github.tbgardner.fitness.acceptance.e2e.support.today
import io.github.tbgardner.fitness.acceptance.helper.HelperSet
import io.github.tbgardner.fitness.acceptance.helper.HelperWorkout
import io.github.tbgardner.fitness.acceptance.helper.HelperWorkoutExercise
import org.junit.Test
import java.net.InetAddress
import java.net.URI
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/*
 * The custom-domain cases of TST-003 (CP-003/US-1, US-6, US-7) on the web app deployed to dev, run in the post-deployment job.
 * The cases of TC-1.3.1 and TC-6.1.1 exist in earlier Test designs too, so these tests and their evidence folders carry TST-003.
 * The addresses are the ones of ARCH-003 §3.1: web host dev.fiare.app, API host api.dev.fiare.app (prod API: api.fiare.app).
 */
private const val DEV_WEB = "https://dev.fiare.app"
private const val DEV_API_HOST = "api.dev.fiare.app"
private const val PROD_API_HOST = "api.fiare.app"

class CustomDomainE2eTest {
    @Test
    fun `tst_003_tc_1_3_1 the calendar at the web address shows the workout on 2026-03-08`() =
        e2eTest("TST-003-TC-1.3.1") { accounts, newVisitor ->
            // Given a verified user with a workout on 2026-03-08 with Barbell Bench Press 5 × 100 kg, on the web app at its web address
            val email = accounts.fixedEmail("lifter@example.com")
            accounts.prepareFixed(email, "Lift2026")
            accounts.helper.logWorkout(email, "Lift2026", benchWorkout())
            val visitor = newVisitor("TST-003-TC-1.3.1")

            // When they log in and show March 2026 in the Calendar
            visitor.seeLoginScreen()
            visitor.logIn(email, "Lift2026")
            visitor.seeSignedIn()
            visitor.showMonthOf("2026-03-08")

            // Then the Calendar shows the workout on 2026-03-08, and the page is at the web address (https, on the domain)
            visitor.dayCellOf("2026-03-08").first().waitFor()
            visitor.seeDotInside("2026-03-08", HistoryTexts.CHEST_DOT)
            assertTrue(visitor.pageAddress().startsWith("$DEV_WEB/") || visitor.pageAddress() == DEV_WEB, "the page is at $DEV_WEB")
            visitor.screenshot("calendar-march-2026")
        }

    @Test
    fun `tst_003_tc_6_1_1 the dev web app at dev_fiare_app shows the dev account's workout on 2026-03-08`() =
        e2eTest("TST-003-TC-6.1.1") { accounts, newVisitor ->
            // Given the dev deployment, and a dev account with a workout on 2026-03-08 (dev accounts are not in prod)
            val email = accounts.fixedEmail("dev.lifter@example.com")
            accounts.prepareFixed(email, "Lift2026")
            accounts.helper.logWorkout(email, "Lift2026", benchWorkout())
            val visitor = newVisitor("TST-003-TC-6.1.1")

            // When its user opens https://dev.fiare.app, logs in and shows March 2026 in the Calendar
            // (a browser refuses a page whose certificate is not valid for the host, so the page loading proves the certificate)
            visitor.page.navigate(DevStack.APP_URL)
            visitor.seeLoginScreen()
            assertAtDevWebAddress(visitor)
            visitor.logIn(email, "Lift2026")
            visitor.seeSignedIn()
            visitor.showMonthOf("2026-03-08")

            // Then the dev web app is shown with a valid certificate, and the Calendar shows the workout on 2026-03-08
            assertAtDevWebAddress(visitor)
            visitor.dayCellOf("2026-03-08").first().waitFor()
            visitor.seeDotInside("2026-03-08", HistoryTexts.CHEST_DOT)
            visitor.screenshot("dev-calendar-march-2026")
        }

    @Test
    fun `tst_003_tc_6_1_2 plain HTTP to dev_fiare_app serves no page or file of the web app`() =
        e2eTest("TST-003-TC-6.1.2") { _, newVisitor ->
            // Given the dev deployment (the name exists: a request that cannot even find the host proves nothing)
            assertResolves("dev.fiare.app")

            // When someone opens http://dev.fiare.app
            val visitor = newVisitor("TST-003-TC-6.1.2")
            // Then no page or file of the web app is served in an HTTP response: not the page, not its files
            listOf("http://dev.fiare.app", "http://dev.fiare.app/", "http://dev.fiare.app/index.html").forEach { url ->
                assertNotServed(url)
            }
            visitor.screenshotOfAddress("http://dev.fiare.app", "http-request")
        }

    @Test
    fun `tst_003_tc_6_2_1 a prod account's email and password fail to log in at dev_fiare_app with the generic error`() =
        e2eTest("TST-003-TC-6.2.1") { _, newVisitor ->
            // Given an account that exists in prod and not in dev: an example.com address and a password no dev account has
            // (no prod account and no secret is used: the dev pool knows neither)
            val prodOnlyEmail = "prod.only.user@example.com"
            val visitor = newVisitor("TST-003-TC-6.2.1")

            // When someone logs in with its email and password at https://dev.fiare.app
            visitor.page.navigate(DevStack.APP_URL)
            visitor.seeLoginScreen()
            assertAtDevWebAddress(visitor)
            visitor.logIn(prodOnlyEmail, "Prod-Only-2026")

            // Then the login fails with the generic error of CP-001/US-2.AC-2
            visitor.seeMessage("auth_error_invalid_credentials")
            visitor.screenshot("generic-error")
        }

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

    private fun benchWorkout() = HelperWorkout(
        dateTime = "2026-03-08T10:00",
        offset = "+00:00",
        exercises = listOf(HelperWorkoutExercise("barbell-bench-press", listOf(HelperSet(5, 100.0)))),
    )

    private fun assertAtDevWebAddress(visitor: Visitor) {
        val address = URI(visitor.pageAddress())
        assertEquals("https", address.scheme, "the web app is served over HTTPS")
        assertEquals("dev.fiare.app", address.host, "the web app is at $DEV_WEB")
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
