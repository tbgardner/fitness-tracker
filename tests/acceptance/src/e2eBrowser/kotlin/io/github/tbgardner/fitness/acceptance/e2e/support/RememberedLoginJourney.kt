package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole
import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.acceptance.helper.HelperSet
import io.github.tbgardner.fitness.acceptance.helper.HelperWorkout
import io.github.tbgardner.fitness.acceptance.helper.HelperWorkoutExercise
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.regex.Pattern
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/*
 * How the browser e2e cases of the remembered login (PLAN-007/TASK-9, TST-007 e2e; CP-007/US-3, US-4) move through the site. The home
 * page is at the web address (DevStack.WEB_APP_URL), the app at the app address (DevStack.APP_URL) (ARCH-007 §3.1). Days pass by the
 * page's clock (Visitor.setClock): the date of a case is moved to the same distance from the day of the run (TST-007 test_data), so
 * the login of a case is the real one of the run and no workout lies in the future.
 */
object HomeTexts {
    /** The home page's only button, a link to the app (ARCH-007 §3.2). */
    const val GET_STARTED = "Get started"
}

/** The exercise of a workout and the dot its day shows on the calendar. */
enum class DotWorkout(val exerciseId: String, val dot: String) {
    SQUAT("back-squat", "Legs dot"),
    BENCH_PRESS("barbell-bench-press", "Chest dot"),
}

/** The app address without a closing slash: the app is shown at the page address that starts with it, with or without the slash. */
private fun appAddress(): String = DevStack.APP_URL.trimEnd('/')

/** The key of the stored end of a login (ARCH-007 §3.1, "The remembered login"). */
private const val STORED_END_KEY = "fitness.auth.endsAt"

/**
 * One workout of [workout] dated [isoDate], logged through the acceptance helper (TST-007 test_data). The account was prepared before.
 * It is logged at the start of the day, in the time zone the browser has too: the API refuses a time in the future, so a later hour of
 * today would fail in every run before that hour.
 */
suspend fun Accounts.logWorkoutOn(email: String, password: String, isoDate: String, workout: DotWorkout) {
    helper.logWorkout(
        email,
        password,
        HelperWorkout(
            dateTime = "${isoDate}T00:00",
            offset = LocalDate.parse(isoDate).atStartOfDay(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("xxx")),
            exercises = listOf(HelperWorkoutExercise(workout.exerciseId, listOf(HelperSet(5, 100.0)))),
        ),
    )
}

/** The page's clock moves on by [duration]. */
fun Visitor.passTime(duration: Duration) = setClock(clockNow().plus(duration))

/** "Closes the tab and opens [address] in a new tab": the new tab is opened first so that the browser stays; the visitor works in it. */
fun Visitor.closeTabAndOpen(address: String): Tab {
    val closing = tab
    val opened = openTab(address)
    closing.close()
    useTab(opened)
    return opened
}

/** "Closes the whole browser and opens [address] in a new tab": a new browser process on the same profile folder. */
fun Visitor.closeBrowserAndOpen(address: String): Tab = restartBrowser(address = address)

/**
 * The calendar is shown at the app address and nobody is asked to log in. Waits for the signed-in screen; nothing is tapped or typed
 * before it, so what is shown is what the browser remembered.
 */
fun Visitor.seeCalendarAtAppAddress() {
    seeSignedIn()
    see(Texts.CALENDAR)
    assertTrue(page.url().startsWith(appAddress()), "the calendar is shown at the app address ${appAddress()}, not at ${page.url()}")
    assertEquals(0, loginButton().count(), "nobody is asked to log in")
}

/** [seeCalendarAtAppAddress] and the day [isoDate] with the dot [workout]: her workouts are shown. Taps only to reach the month. */
fun Visitor.seeCalendarWithWorkout(isoDate: String, workout: DotWorkout) {
    seeCalendarAtAppAddress()
    showMonthOf(isoDate)
    seeDotInside(isoDate, workout.dot)
}

/** The login screen is shown at the app address, with no signed-in screen. */
fun Visitor.seeLoginScreenAtAppAddress() {
    seeLoginScreen()
    assertTrue(page.url().startsWith(appAddress()), "the login screen is shown at the app address ${appAddress()}, not at ${page.url()}")
    assertNoNavigation()
}

/**
 * The home page is shown at the web address: its button "Get started" is there, no signed-in screen is, and the tab did not go through
 * the app's address on the way ("not shown on the way", TST-007 e2e).
 */
fun Visitor.seeHomePage() {
    page.getByRole(AriaRole.LINK, Page.GetByRoleOptions().setName(HomeTexts.GET_STARTED))
        .or(page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(HomeTexts.GET_STARTED)))
        .first().waitFor()
    assertEquals(
        DevStack.WEB_APP_URL.trimEnd('/'),
        page.url().trimEnd('/'),
        "the home page is shown at the web address",
    )
    assertNoNavigation()
    val onTheWay = tab.pages().map { it.address }.filter { it.startsWith(appAddress()) }
    assertTrue(onTheWay.isEmpty(), "the tab did not go through the app's address, but through $onTheWay")
}

/** The login button of the login screen. */
private fun Visitor.loginButton(): Locator = page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(Texts.LOG_IN).setExact(true))

/** No page the tab went through drew [text]. */
fun Visitor.assertNeverDrew(text: String, what: String) {
    val pages = tab.pages().filter { it.drewText(text) }.map { it.address }
    assertTrue(pages.isEmpty(), "$what was not drawn on the way, but pages $pages drew \"$text\"")
}

/** The end of the login the web keeps (ARCH-007 §3.1), as the instant the browser's page reads it. */
fun Visitor.storedLoginEnd(): Instant {
    val stored = page.evaluate("localStorage.getItem('$STORED_END_KEY')") as String?
    return Instant.ofEpochMilli(stored?.toLongOrNull() ?: fail("the browser keeps no end of the login ($STORED_END_KEY)"))
}

/**
 * "Has used the app every day": the clock moves one day at a time, the page is reloaded and shows the calendar each day, until the
 * last whole day before [lastUse]; then the clock is set to [lastUse] and the page is used once more. Using the app must not extend
 * the login, which the cases then show at the end.
 */
fun Visitor.useTheAppEveryDayUntil(lastUse: Instant) {
    while (clockNow().plus(Duration.ofDays(1)) < lastUse) {
        passDays(1)
        page.reload()
        seeCalendarAtAppAddress()
    }
    setClock(lastUse)
    page.reload()
    seeCalendarAtAppAddress()
}

/**
 * "The browser deleted everything that the site kept in it, as Safari does": local and session storage, cookies, databases and caches
 * of the site's address. Done on a page of the site that runs no script of the app (the privacy notice), so that nothing is written
 * back.
 */
fun Visitor.deleteEverythingTheSiteKept() {
    open(DevStack.WEB_APP_URL.trimEnd('/') + "/privacy")
    page.getByText("privacy", Page.GetByTextOptions().setExact(false)).first().waitFor()
    page.evaluate(
        """async () => {
            localStorage.clear();
            sessionStorage.clear();
            for (const db of (await indexedDB.databases?.()) ?? []) indexedDB.deleteDatabase(db.name);
            for (const key of await caches.keys()) await caches.delete(key);
        }""",
    )
    page.context().clearCookies()
    assertEquals(0, (page.evaluate("localStorage.length") as Number).toInt(), "nothing is left in local storage")
}

/** Day cells of the calendar that are shown in [page]: none while the login screen is shown. */
fun workoutDaysShown(page: Page): Int = page.getByLabel(Pattern.compile("^Calendar day ")).count()

/** The password of the fixed accounts Ana and Ben (TST-001 test_data). */
const val FIXED_PASSWORD = "Lift2026"

/**
 * Given: the fixed account [email] has one workout of [workout] on [isoDate] (the helper logs it) and logs in on the login screen with
 * the password; returns when the signed-in screen shows.
 */
suspend fun Visitor.logInAna(accounts: Accounts, email: String, isoDate: String, workout: DotWorkout) {
    accounts.prepareFixed(email, FIXED_PASSWORD)
    accounts.logWorkoutOn(email, FIXED_PASSWORD, isoDate, workout)
    seeLoginScreen()
    logIn(email, FIXED_PASSWORD)
    seeSignedIn()
}

/** [Visitor.signOut], but returns [System.nanoTime] at the tap on "Log out", where "within 5 seconds" starts (CP-007/US-4.AC-4). */
fun Visitor.signOutAndNoteTime(): Long {
    seeSignedIn()
    click(Texts.PROFILE)
    page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(AccountTexts.DELETE_ACCOUNT)).first().waitFor()
    val tapped = System.nanoTime()
    click("Log out")
    return tapped
}
