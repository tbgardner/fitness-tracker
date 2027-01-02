package io.github.tbgardner.fitness.acceptance.e2e

import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole
import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.acceptance.e2e.support.Accounts
import io.github.tbgardner.fitness.acceptance.e2e.support.DotWorkout
import io.github.tbgardner.fitness.acceptance.e2e.support.FIXED_PASSWORD
import io.github.tbgardner.fitness.acceptance.e2e.support.Texts
import io.github.tbgardner.fitness.acceptance.e2e.support.closeTabAndOpen
import io.github.tbgardner.fitness.acceptance.e2e.support.daysAgo
import io.github.tbgardner.fitness.acceptance.e2e.support.deleteEverythingTheSiteKept
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.logInAna
import io.github.tbgardner.fitness.acceptance.e2e.support.logWorkoutOn
import io.github.tbgardner.fitness.acceptance.e2e.support.passTime
import io.github.tbgardner.fitness.acceptance.e2e.support.seeCalendarWithWorkout
import io.github.tbgardner.fitness.acceptance.e2e.support.seeHomePage
import io.github.tbgardner.fitness.acceptance.e2e.support.seeLoginScreenAtAppAddress
import io.github.tbgardner.fitness.acceptance.e2e.support.seeNoDotInside
import io.github.tbgardner.fitness.acceptance.e2e.support.signOutAndNoteTime
import io.github.tbgardner.fitness.acceptance.e2e.support.storedLoginEnd
import io.github.tbgardner.fitness.acceptance.e2e.support.useTheAppEveryDayUntil
import io.github.tbgardner.fitness.acceptance.e2e.support.workoutDaysShown
import org.junit.Test
import java.net.URI
import java.time.Duration
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The remembered login on the web (TST-007 e2e; CP-007/US-3.AC-3, US-4, US-1.AC-1): the full site against dev, or against the local
 * stand-in, where the web app keeps the login in the browser for 30 days. Days pass by the page's clock (TST-007 strategy), so the 30 days
 * take seconds; the date of a case is moved to the same distance from the day of the run, so that no workout is in the future. Ana and
 * Ben are fixed accounts (TST-001 test_data), logged in with a password. The cases that sign in with Apple and Google are in
 * ProviderSignInE2eTest, which runs one after another with the other tests that use the stand-in's accounts (TST-004 test_data).
 */
class RememberedLoginE2eTest {
    @Test
    fun `tst_007_tc_1_1_5 a browser that deleted what the site kept shows the home page`() = e2eTest("TC-1.1.5") { accounts, newVisitor ->
        // Given Ana logged in on this browser, and 8 days later the browser deleted everything that fiare.app kept in it
        val visitor = newVisitor("TC-1.1.5")
        visitor.logInAna(accounts, ana(accounts), visitor.daysAgo(1), DotWorkout.SQUAT)
        visitor.passTime(Duration.ofDays(8))
        visitor.deleteEverythingTheSiteKept()
        visitor.screenshot("everything-deleted")

        // When she opens https://fiare.app
        visitor.closeTabAndOpen(DevStack.WEB_APP_URL)

        // Then the home page is shown
        visitor.seeHomePage()
        visitor.screenshot("home-page")
    }

    @Test
    fun `tst_007_tc_3_3_1 a user who is logged in is not asked to log in when the page is reloaded or opened from a bookmark`() =
        e2eTest("TC-3.3.1") { accounts, newVisitor ->
            val rows = listOf("reloads-the-page", "closes-the-tab-and-opens-a-bookmark")
            for (row in rows) {
                // Given Ana logged in on this browser one hour ago and is at https://fiare.app/app
                val visitor = newVisitor("TC-3.3.1-$row")
                val date = visitor.daysAgo(1)
                visitor.logInAna(accounts, ana(accounts), date, DotWorkout.SQUAT)
                visitor.passTime(Duration.ofHours(1))
                assertTrue(visitor.page.url().startsWith(DevStack.APP_URL.trimEnd('/')), "given: she is at the app address")

                // When she reloads the page, or closes the tab and opens a bookmark of https://fiare.app/app
                if (row == rows[0]) visitor.page.reload() else visitor.closeTabAndOpen(DevStack.APP_URL)

                // Then the calendar with her workouts is shown, and she is not asked to log in
                visitor.seeCalendarWithWorkout(date, DotWorkout.SQUAT)
                visitor.screenshot("calendar")
            }
        }

    @Test
    fun `tst_007_tc_4_1_2 a remembered login opens the calendar from every address of the site`() =
        e2eTest("TC-4.1.2") { accounts, newVisitor ->
            // The case's addresses are read as the address of the stack under test (TST-007 strategy): dev has no www address, so dev
            // runs the http:// row. The www rows run where the real www address leads to the site under test: the local stand-in once
            // its harness serves those hosts (ACCEPTANCE_WWW_ADDRESSES=true, Q-TASK-9-1), and prod.
            val wwwExists = System.getenv("ACCEPTANCE_WWW_ADDRESSES") == "true"
            val rows =
                buildList {
                    add("http-fiare-app" to "http://" + URI(DevStack.WEB_APP_URL).authority)
                    if (wwwExists) {
                        add("https-www-fiare-app" to "https://www.fiare.app")
                        add("http-www-fiare-app" to "http://www.fiare.app")
                    }
                }
            for ((row, address) in rows) {
                // Given a browser that remembers Ana's login of the day before
                val visitor = newVisitor("TC-4.1.2-$row")
                val date = visitor.daysAgo(1)
                visitor.logInAna(accounts, ana(accounts), date, DotWorkout.SQUAT)
                visitor.passTime(Duration.ofDays(1))

                // When she opens <address> in a new tab
                val opened = visitor.closeTabAndOpen(address)

                // Then the calendar with her workouts is shown at the app address, without a tap or a typed field, and with no
                // certificate error (the page was reached: its first page is answered, and a refused certificate answers nothing)
                visitor.seeCalendarWithWorkout(date, DotWorkout.SQUAT)
                val first = opened.pages().firstOrNull()
                assertTrue(first != null && first.status != null, "the address $address was answered, with no certificate error")
                visitor.screenshot("calendar")
            }
        }

    @Test
    fun `tst_007_tc_4_1_3 five minutes before the 30 days are over the calendar is still shown`() =
        e2eTest("TC-4.1.3") { accounts, newVisitor ->
            // Given Ana logged in at 08:00 on day 0, has used the app every day since and did not log out
            val visitor = newVisitor("TC-4.1.3")
            val date = visitor.daysAgo(1)
            visitor.logInAna(accounts, ana(accounts), date, DotWorkout.SQUAT)
            val loggedIn = visitor.clockNow()
            val lastUse = loggedIn.plus(Duration.ofDays(30)).minus(Duration.ofMinutes(5))
            visitor.useTheAppEveryDayUntil(lastUse)

            // When she opens https://fiare.app in a new tab at 07:55 on day 30, 5 minutes before the 30 days are over
            visitor.closeTabAndOpen(DevStack.WEB_APP_URL)

            // Then the calendar with her workouts is shown at the app address, and she is not asked to log in
            visitor.seeCalendarWithWorkout(date, DotWorkout.SQUAT)
            visitor.screenshot("calendar")
        }

    @Test
    fun `tst_007_tc_4_1_4 a new login after a log-out starts its own 30 days`() = e2eTest("TC-4.1.4") { accounts, newVisitor ->
        // Given Ana logged in on day 0 at 08:00, logged out on day 6, and logged in again on the same browser on day 6 at 09:00
        val visitor = newVisitor("TC-4.1.4")
        val email = ana(accounts)
        val date = visitor.daysAgo(1)
        visitor.logInAna(accounts, email, date, DotWorkout.SQUAT)
        val firstLogin = visitor.clockNow()
        visitor.setClock(firstLogin.plus(Duration.ofDays(6)))
        visitor.page.reload()
        visitor.seeSignedIn()
        visitor.signOut()
        visitor.seeLoginScreen()
        visitor.setClock(firstLogin.plus(Duration.ofDays(6)).plus(Duration.ofHours(1)))
        visitor.logIn(email, FIXED_PASSWORD)
        visitor.seeSignedIn()

        // When she opens https://fiare.app on day 30 at 08:05, more than 30 days after the first login and less than 30 days
        // after the second
        visitor.setClock(firstLogin.plus(Duration.ofDays(30)).plus(Duration.ofMinutes(5)))
        visitor.closeTabAndOpen(DevStack.WEB_APP_URL)

        // Then the calendar with her workouts is shown at the app address, and she is not asked to log in
        visitor.seeCalendarWithWorkout(date, DotWorkout.SQUAT)
        visitor.screenshot("calendar")
    }

    @Test
    fun `tst_007_tc_4_2_1 exactly 30 days after the login the home page and the login screen are shown`() =
        e2eTest("TC-4.2.1") { accounts, newVisitor ->
            // Given Ana logged in at 08:00 on day 0, has used the app every day since, the last time at 07:55 on day 30, and did
            // not log out
            val visitor = newVisitor("TC-4.2.1")
            val beforeLogin = visitor.clockNow()
            visitor.logInAna(accounts, ana(accounts), visitor.daysAgo(1), DotWorkout.SQUAT)
            val afterLogin = visitor.clockNow()
            // The end of the login is what the web keeps (ARCH-007 §3.1). It is 30 days after the login, not more and not less:
            // the login happened between the two readings of the page's clock.
            val end = visitor.storedLoginEnd()
            assertTrue(
                end >= beforeLogin.plus(Duration.ofDays(30)) && end <= afterLogin.plus(Duration.ofDays(30)),
                "the login ends 30 days after it, but ends at $end (login between $beforeLogin and $afterLogin)",
            )
            visitor.useTheAppEveryDayUntil(end.minus(Duration.ofMinutes(5)))

            // When she opens https://fiare.app at 08:00 on day 30, exactly 30 days after she logged in, and then https://fiare.app/app
            visitor.setClock(end)
            visitor.closeTabAndOpen(DevStack.WEB_APP_URL)
            // Then the first shows the home page
            visitor.seeHomePage()
            visitor.screenshot("home-page")
            // and the second the login screen: using the app has not extended the login
            visitor.closeTabAndOpen(DevStack.APP_URL)
            visitor.seeLoginScreenAtAppAddress()
            visitor.screenshot("login-screen")
        }

    @Test
    fun `tst_007_tc_4_3_1 after a log-out the home page and the login screen are shown in a new tab`() =
        e2eTest("TST-007_TC-4.3.1") { accounts, newVisitor ->
            // Given Ana is logged in on a browser
            val visitor = newVisitor("TST-007_TC-4.3.1")
            visitor.logInAna(accounts, ana(accounts), visitor.daysAgo(1), DotWorkout.SQUAT)

            // When she logs out, opens https://fiare.app in a new tab, and then https://fiare.app/app
            visitor.signOut()
            visitor.seeLoginScreen()
            visitor.closeTabAndOpen(DevStack.WEB_APP_URL)
            // Then the first shows the home page
            visitor.seeHomePage()
            visitor.screenshot("home-page")
            // and the second the login screen
            visitor.closeTabAndOpen(DevStack.APP_URL)
            visitor.seeLoginScreenAtAppAddress()
            visitor.screenshot("login-screen")
        }

    @Test
    fun `tst_007_tc_4_4_1 a log-out in one tab reaches the other tab within 5 seconds`() = e2eTest("TC-4.4.1") { accounts, newVisitor ->
        // Given Ana has the web app open in two tabs of one browser. Tab 2 shows her workout of the day before yesterday
        val visitor = newVisitor("TC-4.4.1")
        val date = visitor.daysAgo(2)
        visitor.logInAna(accounts, ana(accounts), date, DotWorkout.SQUAT)
        val tab1 = visitor.tab
        val tab2 = visitor.openTab(DevStack.APP_URL)
        visitor.useTab(tab2)
        visitor.seeCalendarWithWorkout(date, DotWorkout.SQUAT)
        visitor.screenshot("tab-2-before")
        visitor.useTab(tab1)

        // When she logs out in tab 1, and nobody touches tab 2
        val loggedOutAt = visitor.signOutAndNoteTime()
        visitor.seeLoginScreen()

        // Then within 5 seconds of the log-out tap tab 2 shows the login screen and no workout data
        val left = WITHIN_MS - (System.nanoTime() - loggedOutAt) / 1_000_000.0
        tab2.page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(Texts.LOG_IN).setExact(true)).first()
            .waitFor(Locator.WaitForOptions().setTimeout(maxOf(left, 1.0)))
        assertEquals(0, workoutDaysShown(tab2.page), "tab 2 shows no workout data")
        visitor.useTab(tab2)
        visitor.screenshot("tab-2-after")
    }

    @Test
    fun `tst_007_tc_4_4_2 after another user logged in in tab 1 tab 2 shows his calendar and nothing of the first user`() =
        e2eTest("TC-4.4.2") { accounts, newVisitor ->
            // Given Ana had the web app open in two tabs of one browser and logged out in tab 1. Ben then logged in in tab 1
            val visitor = newVisitor("TC-4.4.2")
            val anaDate = visitor.daysAgo(2)
            val benDate = visitor.daysAgo(1)
            val anaEmail = ana(accounts)
            val benEmail = accounts.fixedEmail("ben@example.com")
            accounts.prepareFixed(benEmail, FIXED_PASSWORD)
            accounts.logWorkoutOn(benEmail, FIXED_PASSWORD, benDate, DotWorkout.BENCH_PRESS)
            visitor.logInAna(accounts, anaEmail, anaDate, DotWorkout.SQUAT)
            val tab1 = visitor.tab
            val tab2 = visitor.openTab(DevStack.APP_URL)
            visitor.useTab(tab2)
            visitor.seeCalendarWithWorkout(anaDate, DotWorkout.SQUAT)
            visitor.useTab(tab1)
            visitor.signOut()
            visitor.seeLoginScreen()
            visitor.logIn(benEmail, FIXED_PASSWORD)
            visitor.seeSignedIn()
            visitor.screenshot("ben-in-tab-1")

            // When tab 2 is reloaded at the app address
            visitor.useTab(tab2)
            visitor.page.reload()

            // Then tab 2 shows Ben's calendar with his workout, and no data of Ana. Nobody is asked to log in
            visitor.seeCalendarWithWorkout(benDate, DotWorkout.BENCH_PRESS)
            if (YearMonth.from(LocalDate.parse(anaDate)) == YearMonth.from(LocalDate.parse(benDate))) {
                visitor.seeNoDotInside(anaDate, DotWorkout.SQUAT.dot)
            }
            assertEquals(0, visitor.page.getByText(anaEmail).count(), "no data of Ana is shown")
            visitor.screenshot("tab-2-bens-calendar")
        }

    private fun ana(accounts: Accounts): String = accounts.fixedEmail("ana@example.com")

    private companion object {
        /** "Within 5 seconds" (CP-007/US-4.AC-4). */
        const val WITHIN_MS = 5_000.0
    }
}
