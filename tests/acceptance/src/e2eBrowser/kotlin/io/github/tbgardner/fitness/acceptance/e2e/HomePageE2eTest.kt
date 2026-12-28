package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.acceptance.e2e.support.ACCOUNT_REVEALING_WORDS
import io.github.tbgardner.fitness.acceptance.e2e.support.CalendarDay
import io.github.tbgardner.fitness.acceptance.e2e.support.DotWorkout
import io.github.tbgardner.fitness.acceptance.e2e.support.FIXED_PASSWORD
import io.github.tbgardner.fitness.acceptance.e2e.support.HomeTexts
import io.github.tbgardner.fitness.acceptance.e2e.support.Texts
import io.github.tbgardner.fitness.acceptance.e2e.support.aboutAddress
import io.github.tbgardner.fitness.acceptance.e2e.support.answeredApiRequests
import io.github.tbgardner.fitness.acceptance.e2e.support.appPictures
import io.github.tbgardner.fitness.acceptance.e2e.support.assertHomePageComplete
import io.github.tbgardner.fitness.acceptance.e2e.support.assertNeverDrew
import io.github.tbgardner.fitness.acceptance.e2e.support.assertReadableWithoutScrollingSideways
import io.github.tbgardner.fitness.acceptance.e2e.support.closeBrowserAndOpen
import io.github.tbgardner.fitness.acceptance.e2e.support.closeTabAndOpen
import io.github.tbgardner.fitness.acceptance.e2e.support.daysAgo
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.getStarted
import io.github.tbgardner.fitness.acceptance.e2e.support.homeAddress
import io.github.tbgardner.fitness.acceptance.e2e.support.homeBrowser
import io.github.tbgardner.fitness.acceptance.e2e.support.logInAna
import io.github.tbgardner.fitness.acceptance.e2e.support.logWorkoutOn
import io.github.tbgardner.fitness.acceptance.e2e.support.passTime
import io.github.tbgardner.fitness.acceptance.e2e.support.requestLog
import io.github.tbgardner.fitness.acceptance.e2e.support.seeAboutPageStaysAtItsAddress
import io.github.tbgardner.fitness.acceptance.e2e.support.seeCalendarAtAppAddress
import io.github.tbgardner.fitness.acceptance.e2e.support.seeCalendarDays
import io.github.tbgardner.fitness.acceptance.e2e.support.seeHomePage
import io.github.tbgardner.fitness.acceptance.e2e.support.seeLoginScreenAtAppAddress
import io.github.tbgardner.fitness.acceptance.e2e.support.seeSignUpScreen
import io.github.tbgardner.fitness.acceptance.e2e.support.siteHost
import io.github.tbgardner.fitness.acceptance.e2e.support.textAlternative
import io.github.tbgardner.fitness.acceptance.e2e.support.wcagViolations
import org.junit.Test
import java.net.URI
import java.time.Duration
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The cases of the home page and the app address that run in a browser (TST-007 e2e; CP-007/US-1, US-2, US-3, US-6): the full site
 * (home page, `/about`, web app) against dev, or against the local stand-in, which serves the same addresses. The cases' prod
 * addresses are read as the dev ones (TST-007 strategy): https://fiare.app is the web address of the stack under test, `/about`
 * below it and https://fiare.app/app its app address. Ana and Ben are fixed accounts (TST-001 test_data); the date of a case is moved
 * to the same distance from the day of the run, so that no workout is in the future (TST-007 test_data). The case TC-3.2.2, which
 * signs in with Apple and Google, is in ProviderSignUpLoginE2eTest, which runs apart from the tests that use no provider account.
 */
class HomePageE2eTest {
    @Test
    fun `tst_007_tc_1_1_3 all downloads of the home page together are at most 1 MB and none is a file of the web app`() =
        homeBrowser("TC-1.1.3") { browser ->
            // Given a browser with an empty cache that remembers no login (a new browser)
            // When a visitor opens https://fiare.app and scrolls to the end, until all three app pictures are shown
            browser.open(homeAddress())
            browser.scrollToEnd()
            assertEquals(3, appPictures(browser.page).size, "all three app pictures are shown")
            browser.screenshot("scrolled-to-the-end")

            // Then all downloads together are at most 1 MB (1,000,000 bytes), and none of them is a file of the web app
            val received = browser.bytesReceived()
            assertTrue(received <= MEGABYTE, "the page and its files together are $received bytes, more than $MEGABYTE")
            val appFiles = browser.downloadedAddresses().filter { URI(it).path.let { path -> path == "/app" || path.startsWith("/app/") } }
            assertTrue(appFiles.isEmpty(), "a file of the web app was downloaded: $appFiles")
        }

    @Test
    fun `tst_007_tc_1_1_4 the page sets no cookie and the browser asks no other host than fiare app`() {
        val rows = listOf("home-page" to homeAddress(), "about" to aboutAddress())
        for ((row, address) in rows) {
            homeBrowser("TC-1.1.4-$row") { browser ->
                // Given a browser with no cookies that remembers no login
                // When a visitor opens <address> and scrolls to the end
                browser.open(address)
                browser.scrollToEnd()
                browser.screenshot("scrolled-to-the-end")

                // Then the page sets 0 cookies, and the browser sends 0 requests to any host other than fiare.app
                assertEquals(emptyList(), browser.cookies(), "the page at $address sets cookies")
                val others = browser.requestedAddresses().filter { it.startsWith("http") && URI(it).host != siteHost() }
                assertEquals(emptyList(), others, "the browser sent requests to hosts other than ${siteHost()}")
            }
        }
    }

    @Test
    fun `tst_007_tc_1_3_1 the home page shows three app pictures with text alternatives, with made-up workouts and no email address`() =
        homeBrowser("TC-1.3.1") { browser ->
            // Given the home page
            browser.open(homeAddress())
            browser.scrollToEnd()

            // When a visitor looks at its app pictures
            val pictures = appPictures(browser.page)
            browser.screenshot("pictures")

            // Then there are three: logging a workout, the calendar and the records
            assertEquals(3, pictures.size, "there are three app pictures")
            val alternatives = pictures.map { it.textAlternative() }
            // (in the order of the page; the first words of a text alternative name the picture's subject)
            listOf("workout", "calendar", "records").forEachIndexed { index, subject ->
                val subjectOfPicture = alternatives[index].substringBefore(":")
                assertTrue(
                    subjectOfPicture.contains(subject, ignoreCase = true),
                    "picture ${index + 1} is not about the $subject: ${alternatives[index]}",
                )
            }
            // each has a text alternative that says what it shows,
            alternatives.forEach { assertTrue(it.isNotBlank(), "a picture has no text alternative") }
            // shows only made-up workouts (the ui test of the pictures proves it; here no text of a picture holds an email address)
            // and none shows an email address
            alternatives.forEach { assertTrue(!it.contains("@"), "a text alternative holds an email address: $it") }
        }

    @Test
    fun `tst_007_tc_1_4_1 with JavaScript turned off the home page is shown with all its text, pictures and links`() =
        e2eTest("TC-1.4.1") { accounts, newVisitor ->
            val rows = listOf("remembers-no-login", "remembers-anas-login-of-the-day-before")
            for (row in rows) {
                // Given a browser that remembers no login, or Ana's login of the day before, and in which JavaScript is then turned off
                val visitor = newVisitor("TC-1.4.1-$row")
                if (row == rows[1]) {
                    visitor.logInAna(accounts, accounts.fixedEmail("ana@example.com"), visitor.daysAgo(1), DotWorkout.SQUAT)
                    visitor.passTime(Duration.ofDays(1))
                }
                // When the visitor opens https://fiare.app
                visitor.restartBrowser(javaScript = false, address = homeAddress())

                // Then the home page is shown with all its text, its three app pictures and its links
                assertHomePageComplete(visitor.page)
                assertEquals(homeAddress(), visitor.page.url().trimEnd('/'), "the home page is shown at its address")
                visitor.assertNoNavigation()
                visitor.screenshot("home-page-without-javascript")
            }
        }

    @Test
    fun `tst_007_tc_1_6_1 the home page can be read to the end without scrolling sideways at 360 px and at 1280 px`() {
        for (width in listOf(360, 1280)) {
            homeBrowser("TC-1.6.1-$width", width) { browser ->
                // Given a browser window <width> wide
                // When a visitor opens https://fiare.app and reads the page to the end
                browser.open(homeAddress())
                browser.scrollToEnd()
                browser.screenshot("read-to-the-end")

                // Then all of it can be read without scrolling sideways, and no text or picture is cut off at the side
                assertReadableWithoutScrollingSideways(browser.page, width)
            }
        }
    }

    @Test
    fun `tst_007_tc_1_6_2 the automated accessibility scan for WCAG 2_1 AA reports no violation at 360 px and at 1280 px`() {
        for (width in listOf(360, 1280)) {
            homeBrowser("TC-1.6.2-$width", width) { browser ->
                // Given the home page in a browser window <width> wide
                browser.open(homeAddress())
                browser.scrollToEnd()

                // When the automated accessibility scan for WCAG 2.1 AA runs on the whole page
                val violations = wcagViolations(browser.page)
                browser.screenshot("scanned")

                // Then it reports 0 violations
                assertEquals(emptyList(), violations, "the scan at $width px reports violations")
            }
        }
    }

    @Test
    fun `tst_007_tc_2_1_1 Get started shows the login screen in the same tab and Sign up then opens the sign-up screen`() =
        e2eTest("TC-2.1.1") { _, newVisitor ->
            // Given the home page at https://fiare.app, in a browser that remembers no login
            val visitor = newVisitor("TC-2.1.1")
            visitor.closeBrowserAndOpen(homeAddress())
            visitor.seeHomePage()
            visitor.screenshot("home-page")

            // When the visitor chooses "Get started", and then "Sign up" on the screen that opens
            getStarted(visitor.page).first().click()

            // Then "Get started" shows the login screen of the web app in the same tab, and no new tab opens
            visitor.seeLoginScreenAtAppAddress()
            assertEquals(1, visitor.page.context().pages().size, "no new tab opened")
            visitor.screenshot("login-screen")
            // "Sign up" then opens the sign-up screen
            visitor.click(Texts.SIGN_UP)
            visitor.seeSignUpScreen()
            assertEquals(1, visitor.page.context().pages().size, "no new tab opened")
            visitor.screenshot("sign-up-screen")
        }

    @Test
    fun `tst_007_tc_2_1_2 Get started on about opens the app with the calendar when a login is remembered`() =
        e2eTest("TC-2.1.2") { accounts, newVisitor ->
            // Given a browser that remembers Ana's login of the day before, with https://fiare.app/about open
            val visitor = newVisitor("TC-2.1.2")
            val date = visitor.daysAgo(1)
            visitor.logInAna(accounts, accounts.fixedEmail("ana@example.com"), date, DotWorkout.SQUAT)
            visitor.passTime(Duration.ofDays(1))
            visitor.closeTabAndOpen(aboutAddress())
            visitor.seeAboutPageStaysAtItsAddress()
            visitor.screenshot("about")

            // When she chooses "Get started"
            getStarted(visitor.page).first().click()

            // Then the app opens and shows the calendar with her workouts. She is not asked to log in
            visitor.seeCalendarAtAppAddress()
            visitor.seeCalendarDays(listOf(CalendarDay(date, DotWorkout.SQUAT)))
            visitor.assertNeverDrew(Texts.LOG_IN, "the login screen")
            visitor.screenshot("calendar")
        }

    @Test
    fun `tst_007_tc_3_2_1 logging in at the app address shows only the user's workouts of the two days`() =
        e2eTest("TC-3.2.1") { accounts, newVisitor ->
            // Given Ana, a verified user, on the login screen at https://fiare.app/app. She has two workouts. Ben has one on a third day
            val visitor = newVisitor("TC-3.2.1")
            val ana = accounts.fixedEmail("ana.lifter@example.com")
            val ben = accounts.fixedEmail("ben@example.com")
            val first = visitor.daysAgo(3)
            val second = visitor.daysAgo(1)
            val bens = visitor.daysAgo(2)
            accounts.prepareFixed(ana, FIXED_PASSWORD)
            accounts.logWorkoutOn(ana, FIXED_PASSWORD, first, DotWorkout.SQUAT)
            accounts.logWorkoutOn(ana, FIXED_PASSWORD, second, DotWorkout.BENCH_PRESS)
            accounts.prepareFixed(ben, FIXED_PASSWORD)
            accounts.logWorkoutOn(ben, FIXED_PASSWORD, bens, DotWorkout.SQUAT)
            visitor.seeLoginScreenAtAppAddress()
            visitor.screenshot("login-screen")

            // When she logs in with ana.lifter@example.com and her correct password
            visitor.logIn(ana, FIXED_PASSWORD)

            // Then the Calendar shows her workouts of the two days, and nobody else's. The address still begins with the app address
            visitor.seeCalendarAtAppAddress()
            visitor.seeCalendarDays(
                listOf(CalendarDay(first, DotWorkout.SQUAT), CalendarDay(second, DotWorkout.BENCH_PRESS), CalendarDay(bens, null)),
            )
            visitor.screenshot("calendar")
        }

    @Test
    fun `tst_007_tc_3_5_1 logging out in the web app shows the login screen at the app address and not the home page`() =
        e2eTest("TC-3.5.1") { accounts, newVisitor ->
            // Given Ana is logged in to the web app at https://fiare.app/app
            val visitor = newVisitor("TC-3.5.1")
            visitor.logInAna(accounts, accounts.fixedEmail("ana@example.com"), visitor.daysAgo(1), DotWorkout.SQUAT)
            visitor.seeCalendarAtAppAddress()

            // When she logs out
            visitor.signOut()

            // Then the same tab shows the login screen at the app address, not the home page
            visitor.seeLoginScreenAtAppAddress()
            assertEquals(1, visitor.page.context().pages().size, "the login screen is shown in the same tab")
            assertEquals(0, getStarted(visitor.page).count(), "the home page is not shown")
            visitor.assertNeverDrew(HomeTexts.GET_STARTED, "the home page")
            visitor.screenshot("login-screen")
        }

    @Test
    fun `tst_007_tc_3_6_1 the dev address shows the home page and the dev address of the app shows the login screen and dev data`() =
        e2eTest("TC-3.6.1") { accounts, newVisitor ->
            // Given the dev deployment, a browser that remembers no login, and an account dev.lifter@example.com that exists only in
            // dev, with one workout
            val visitor = newVisitor("TC-3.6.1")
            val email = accounts.fixedEmail("dev.lifter@example.com")
            val date = visitor.daysAgo(1)
            accounts.prepareFixed(email, FIXED_PASSWORD)
            accounts.logWorkoutOn(email, FIXED_PASSWORD, date, DotWorkout.BENCH_PRESS)

            // When someone opens https://dev.fiare.app, then https://dev.fiare.app/app, and logs in there with the dev account
            visitor.closeBrowserAndOpen(homeAddress())
            visitor.seeHomePage()
            visitor.screenshot("home-page")
            visitor.open(DevStack.APP_URL)
            visitor.seeLoginScreenAtAppAddress()
            visitor.screenshot("login-screen")
            visitor.logIn(email, FIXED_PASSWORD)

            // Then the first address shows the home page and the second the login screen of the dev web app, both with a valid
            // certificate (each page was answered: a refused certificate answers nothing)
            val answered = visitor.tab.pages().filter { !it.sameDocument }
            assertTrue(
                answered.size >= 2 &&
                    answered.all {
                        it.status != null
                    },
                "both addresses were answered with no certificate error: $answered",
            )
            // After the login the calendar shows the dev workout, and every request for data goes to dev, none to prod
            visitor.seeCalendarDays(listOf(CalendarDay(date, DotWorkout.BENCH_PRESS)))
            visitor.screenshot("calendar")
            val api = visitor.answeredApiRequests()
            assertTrue(api.isNotEmpty(), "the calendar asked the dev API at ${DevStack.API_URL}")
            val hosts = visitor.requestLog().all().map { it.host }.filter { it.isNotEmpty() }.toSet()
            val prod = hosts.intersect(PROD_HOSTS)
            assertTrue(prod.isEmpty(), "a request went to prod: $prod")
            val data = visitor.requestLog().all().filter {
                it.host != siteHost() &&
                    it.host != URI(DevStack.API_URL).host &&
                    !(it.host.startsWith("cognito-idp.") && it.host.endsWith(".amazonaws.com"))
            }
            assertEquals(
                emptyList(),
                data.map {
                    it.url
                },
                "requests went to hosts that are neither the dev site, the dev API nor the sign-in service",
            )
        }

    @Test
    fun `tst_007_tc_3_7_1 an account of prod that does not exist in dev gets the generic login error at the dev app address`() =
        e2eTest("TC-3.7.1") { _, newVisitor ->
            // Given Ana's account exists in prod and not in dev: an address that has no account in dev (TST-007 test_data)
            val visitor = newVisitor("TC-3.7.1")
            val prodOnly = "ana.lifter+prod-only-${Random.nextLong(0, 1L shl 40).toString(36)}@example.com"
            visitor.seeLoginScreenAtAppAddress()

            // When someone logs in at https://dev.fiare.app/app with it and her correct prod password
            visitor.logIn(prodOnly, FIXED_PASSWORD)

            // Then the login fails with the single generic error that is also shown for a wrong password. It does not say which field was
            // wrong or that the account doesn't exist
            visitor.seeMessage("auth_error_invalid_credentials")
            visitor.seeLoginScreen()
            visitor.assertNoNavigation()
            val shown = visitor.page.locator("body").evaluate(
                "b => [...b.querySelectorAll('*'), ...(b.shadowRoot ? b.shadowRoot.querySelectorAll('*') : [])]" +
                    ".map(e => (e.getAttribute('aria-label') || '') + ' ' + [...e.childNodes].filter(n => n.nodeType === 3).map(n => n.textContent).join(' ')).join('\\n')",
            ) as String
            assertTrue(
                !ACCOUNT_REVEALING_WORDS.matcher(shown).find(),
                "the screen says which field was wrong or that the account does not exist: $shown",
            )
            visitor.screenshot("generic-error")
        }

    @Test
    fun `tst_007_tc_6_1_1 about is shown without a login at its own address with and without a remembered login`() =
        e2eTest("TC-6.1.1") { accounts, newVisitor ->
            val rows = listOf("remembers-no-login", "remembers-anas-login-of-the-day-before")
            for (row in rows) {
                // Given the deployment, and a browser that remembers no login, or Ana's login of the day before
                val visitor = newVisitor("TC-6.1.1-$row")
                if (row == rows[1]) {
                    visitor.logInAna(accounts, accounts.fixedEmail("ana@example.com"), visitor.daysAgo(1), DotWorkout.SQUAT)
                    visitor.passTime(Duration.ofDays(1))
                }

                // When someone opens https://fiare.app/about
                visitor.closeTabAndOpen(aboutAddress())

                // Then the page is shown without a login, and the address stays https://fiare.app/about
                visitor.seeAboutPageStaysAtItsAddress()
                visitor.assertNeverDrew(Texts.LOG_IN, "a login screen")
                visitor.screenshot("about")
            }
        }

    private companion object {
        /** 1 MB counts as 1,000,000 bytes (TST-007 strategy). */
        const val MEGABYTE = 1_000_000L

        /** The hosts of prod: a page of dev asks none of them (CP-007/US-3.AC-6). */
        val PROD_HOSTS = setOf("fiare.app", "www.fiare.app", "api.fiare.app")
    }
}
