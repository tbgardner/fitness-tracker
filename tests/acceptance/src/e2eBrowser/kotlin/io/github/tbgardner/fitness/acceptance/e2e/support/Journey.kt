package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Browser
import com.microsoft.playwright.BrowserContext
import com.microsoft.playwright.BrowserType
import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.Playwright
import com.microsoft.playwright.options.AriaRole
import com.microsoft.playwright.options.WaitForSelectorState
import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.acceptance.e2e.WorkoutTexts
import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper
import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import io.github.tbgardner.fitness.acceptance.helper.CodeKind
import io.github.tbgardner.fitness.acceptance.helper.SignUpCapReachedException
import io.github.tbgardner.fitness.acceptance.helper.StoredCode
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.AssumptionViolatedException
import java.io.File
import java.nio.file.Paths
import java.security.MessageDigest
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import java.util.regex.Pattern
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.fail
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/*
 * Browser e2e (TST-001 levels: e2e): Playwright drives the web app deployed to dev (DevStack.WEB_APP_URL). Codes and the admin
 * calls come only from the acceptance helper (Q-TASK-12-3). Elements are found by the visible text and accessibility labels:
 * the texts the Spec gives, and the values of the message resources of DES-001 §3.1, read from the app's string resources, so
 * the tests hold whatever the wording. Neither the Spec nor the Design names the field labels, the privacy-notice checkbox or
 * the password-reset buttons; they are the words in [Texts] (PLAN-001/TASK-14 Q-TASK-14-1). Codes and passwords are never printed.
 */
/** The group of the empty month on the calendar (DES-002 §3.2). */
private const val EMPTY_MONTH = "Empty month"

/** The muscle groups an exercise card starts its second line with. */
private const val MUSCLE_GROUPS = "Chest|Back|Legs|Shoulders|Arms|Core"

/** Above the 15 s after which the app itself gives a save up (ARCH-005 Q-2). */
private const val SAVE_LIMIT_MS = 20_000L

object Texts {
    const val SIGN_UP = "Sign up"
    const val LOG_IN = "Log in"
    const val FORGOT_PASSWORD = "Forgot password"

    // Q-TASK-14-1 (answered, tech lead: confirmed): not given by the Spec or the Design; the implementing screens use these words.
    const val EMAIL = "Email"
    const val PASSWORD = "Password"
    const val NEW_PASSWORD = "New password"
    const val CODE = "Code"
    const val PRIVACY_NOTICE = "privacy notice"
    const val VERIFY = "Verify"
    const val SEND_RESET_CODE = "Send reset code"
    const val CHANGE_PASSWORD = "Change password"

    // Q-TASK-14-3 (answered, tech lead: confirmed): the signed-in screens' names; the Spec says "calendar", "PRs" and "profile".
    const val CALENDAR = "Calendar"
    const val PRS = "PRs"
    const val PROFILE = "Profile"
}

/** The values of the auth message resources (DES-001 §3.1), read from the app's `strings.xml`. */
object Messages {
    private val values: Map<String, String> by lazy {
        val file = generateSequence(Paths.get("").toAbsolutePath()) { it.parent }
            .map { it.resolve("app/src/commonMain/composeResources/values/strings.xml").toFile() }
            .firstOrNull { it.exists() } ?: fail("the app's string resources were not found")
        Regex("""<string name="([a-z_]+)">(.*?)</string>""").findAll(file.readText()).associate {
            it.groupValues[1] to
                unescape(it.groupValues[2])
        }
    }

    private fun unescape(value: String) = value.replace("\\'", "'").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")

    operator fun get(key: String): String = values[key] ?: fail("no message resource $key")
}

/**
 * FLC-047 (TST-001 test_data: Monthly cap): skips the calling test when the month's sign-ups in the dev pool have reached the cap
 * (acceptance.signUpCap, default 9000), before it signs up a brand-new user.
 */
suspend fun requireSignUpRoom(helper: AcceptanceHelper) {
    val count = helper.signUpsThisMonth()
    if (count >= DevStack.SIGN_UP_CAP) {
        val next = java.time.YearMonth.now(java.time.ZoneOffset.UTC).plusMonths(1).atDay(1)
        throw AssumptionViolatedException(
            "monthly test sign-up cap reached ($count/${DevStack.SIGN_UP_CAP}): no new test users until $next",
        )
    }
}

/** One account's code and status, through the helper (TST-001 test_data). [caseId] names the test, for its fixed accounts. */
class Accounts(private val caseId: String = "") : AutoCloseable {
    val helper = AcceptanceHelper()
    private val emails = Collections.synchronizedList(mutableListOf<String>())

    /**
     * The test's fixed account for [caseEmail] (TST-001 test_data, FLC-046): `user+fixed-<slot>-<test key>@example.com`, the same
     * in every run, never removed. Use it with [Visitor.logInAsFixed]; a test whose case is about sign-up, verification, a password
     * change or account deletion uses [email] instead.
     */
    fun fixedEmail(caseEmail: String): String {
        val (local, domain) = caseEmail.split("@").also { require(it.size == 2 && it[1] == "example.com") }
        return "$local+fixed-$SLOT-${fixedKey("$caseId|$caseEmail")}@$domain".lowercase()
    }

    /** Makes the fixed account verified, signing in with [password], and with no data (FLC-046), through the helper. */
    suspend fun prepareFixed(email: String, password: String) {
        val created =
            try {
                helper.prepareFixedAccount(email, password)
            } catch (e: SignUpCapReachedException) {
                // FLC-047: the account would have had to be signed up past the monthly cap.
                throw AssumptionViolatedException(e.message)
            }
        if (created) fixedCreated.incrementAndGet() else fixedReused.incrementAndGet()
    }

    /** A fresh tagged example.com email, registered for removal (TST-001 test_data). Skips the test at the monthly cap (FLC-047). */
    fun email(caseEmail: String): String {
        runBlocking { requireSignUpRoom(helper) }
        val (local, domain) = caseEmail.split("@")
        return "$local+$RUN_ID-${Random.nextLong(0, 36L * 36 * 36 * 36 * 36 * 36).toString(36).padStart(6, '0')}@$domain".lowercase()
            .also { emails += it }
    }

    /** Waits for a code newer than [previous] and returns it. */
    suspend fun awaitCode(email: String, kind: CodeKind, previous: StoredCode?): StoredCode = withTimeout(60.seconds) {
        var found: StoredCode? = null
        while (found == null) {
            val newest = helper.newestCode(email, kind)
            if (newest != null && newest.storedAt != previous?.storedAt) found = newest else delay(1.seconds)
        }
        found
    }

    suspend fun assertStatus(expected: AccountStatus, email: String, what: String) =
        assertEquals(expected, helper.accountStatus(email), what)

    override fun close() = runBlocking {
        val failures = mutableListOf<Exception>()
        synchronized(emails) { emails.toList() }.forEach {
            try {
                helper.deleteUser(it)
            } catch (e: Exception) {
                failures += e
            }
        }
        if (failures.isNotEmpty()) {
            throw IllegalStateException("removal of ${failures.size} test user(s) failed").apply {
                failures.forEach(::addSuppressed)
            }
        }
    }

    companion object {
        private val RUN_ID: String = System.getenv("GITHUB_RUN_ID")?.let { "r$it" } ?: "local"

        /** The run slot of the fixed accounts: acceptance.accountSlot, or "web". */
        private val SLOT: String = DevStack.ACCOUNT_SLOT.ifEmpty { "web" }

        private val fixedCreated = AtomicInteger()
        private val fixedReused = AtomicInteger()

        init {
            // One line per run (FLC-046): counts only, never an email (CI logs are public).
            Runtime.getRuntime().addShutdownHook(
                Thread { println("fixed test accounts ($SLOT): ${fixedCreated.get()} signed up, ${fixedReused.get()} reused") },
            )
        }

        private fun fixedKey(text: String): String =
            MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }.take(12)
    }
}

/** One browser session of a visitor on the web app in dev, with screenshots saved per case (build/evidence/<case-id>/). */
class Visitor(private val caseId: String, private val browser: Browser) : AutoCloseable {
    /** The visitor's browser context; a new one after [restartInTimeZone]. */
    internal var context: BrowserContext = newBrowserContext(browser, null)
        private set
    internal lateinit var log: RequestLog
        private set
    var page: Page = openFirstScreen()
        private set
    private var shots = 0

    /** A new page on the web app, with its network log attached before the first request. */
    private fun openFirstScreen(): Page = context.newPage().also {
        log = RequestLog(it)
        it.navigate(DevStack.WEB_APP_URL)
    }

    fun screenshot(what: String) {
        val dir = File(System.getProperty("acceptance.artifactsDir") ?: "build/evidence", caseId).also { it.mkdirs() }
        page.screenshot(Page.ScreenshotOptions().setPath(File(dir, "${++shots}-$what.png").toPath()))
    }

    /**
     * The field with this label: the one labelled exactly so, when there is one. A label such as "Code" is also part of other
     * controls' labels ("Send a new code"), which the substring match would take (FLC-040).
     */
    fun field(label: String): Locator {
        val exact = page.getByLabel(label, Page.GetByLabelOptions().setExact(true))
        return if (exact.count() > 0) exact.first() else page.getByLabel(label, Page.GetByLabelOptions().setExact(false)).first()
    }

    /** The text the field [label] holds: Compose shows a field to the page as an editable element, not as an `<input>`. */
    fun fieldText(label: String): String = field(label).innerText().trim()

    /** Replaces the text of the field [label] with [value], by keyboard (see [replaceTextByKeyboard]). */
    fun fill(label: String, value: String) = field(label).replaceTextByKeyboard(value)

    /**
     * Chooses the button named exactly [name], or the card of the exercise [name] in the picker. Not by its text: the search field
     * that holds the same text can come first and take the click (FLC-015).
     */
    fun choose(name: String) = buttonOrCard(name).clickByMouse()

    /**
     * The button named exactly [name], or the exercise card of [name]: a card is named by the exercise and its muscle groups, such as
     * "Back Squat" and "Legs, core" (CP-005/US-6.AC-4). A group must follow, so that "Back Squat set 2 ..." is not taken.
     */
    fun buttonOrCard(name: String): Locator {
        // Playwright turns the Pattern into a JavaScript regular expression, which has no \Q...\E: escape the name by hand.
        val escaped = name.replace(Regex("""[.*+?^${'$'}{}()|\[\]\\]""")) { "\\" + it.value }
        val named = Pattern.compile("^$escaped([,\\s]*($MUSCLE_GROUPS)\\b.*)?$")
        return page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(named))
    }

    /** Clicks the button with this text, with the mouse (Compose draws on a canvas; see [clickByMouse]). */
    fun click(text: String) = page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(text)).clickByMouse()

    /**
     * Starts a new workout with the calendar's own "Log workout" button. An empty month and a selected day without a workout each
     * have a button with that text too, inside the groups "Empty month" and "Day panel" (DES-002 §3.2): those are not pressed
     * (FLC-040). A button is inside a group when the group's element is its ancestor in the accessibility tree. If the tree turns
     * out not to nest them, nothing is excluded and the last button is pressed: the app draws the floating button after the
     * screen's content (SignedInShell.kt), so it comes last in the tree's order.
     */
    fun startNewWorkout() {
        val buttons = page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(WorkoutTexts.LOG_WORKOUT))
        buttons.first().waitFor(Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED))
        val outside = buttons.evaluateAll(
            "els => els.map(e => !e.closest('[aria-label=\"$EMPTY_MONTH\"],[aria-label=\"$DAY_PANEL\"]'))",
        ) as List<*>
        val index = outside.lastIndexOf(true).takeIf { it >= 0 } ?: fail("every \"${WorkoutTexts.LOG_WORKOUT}\" button is inside a group")
        buttons.nth(index).clickByMouse()
    }

    /** An offer: a button or a link with this text (not any text on the page). */
    fun seeOffer(text: String) {
        page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(text))
            .or(page.getByRole(AriaRole.LINK, Page.GetByRoleOptions().setName(text)))
            .first().waitFor()
    }

    fun see(text: String) = page.getByText(text).first().waitFor()

    /**
     * Shows the exercise search of the workout screen. In a wide window the exercise list is always open and "Add exercise" is only
     * its heading; in a narrow one the button "Add exercise" opens it (ARCH-005 D-9). Waits for whichever of the two is there.
     */
    fun openExerciseSearch() {
        val search = page.getByLabel(WorkoutTexts.SEARCH_EXERCISES, Page.GetByLabelOptions().setExact(false))
        val button = page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(WorkoutTexts.ADD_EXERCISE))
        waitUntil("the exercise search or the button \"${WorkoutTexts.ADD_EXERCISE}\" is shown") {
            search.count() > 0 || button.count() > 0
        }
        if (search.count() == 0) button.clickByMouse()
    }

    /**
     * Clicks "Save workout" and waits until the save has finished. The calendar home is shown at once, while the workout is still
     * being saved; "Log workout" can be pressed only after the API stored it, and the saving mark is gone then (CP-005/US-3,
     * ARCH-005 D-6). The page doesn't tell a disabled button from an enabled one, so the mark is what counts; it is on the day's
     * cell, and the days are drawn only once the month is loaded, so a month without days says nothing yet. If the app shows an
     * error instead, or the save has not ended after [SAVE_LIMIT_MS], the case fails with a screenshot.
     */
    fun saveWorkout() {
        click(WorkoutTexts.SAVE_WORKOUT)
        val logWorkout = page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(WorkoutTexts.LOG_WORKOUT))
        val days = page.getByLabel(Pattern.compile("^Calendar day "))
        val savingMark = page.getByLabel(Pattern.compile("^Calendar day .*, (Saving|Not saved)"))
        val errors = listOf("workout_error_not_saved", "auth_error_unexpected").map { Messages[it] }
        val deadline = System.currentTimeMillis() + SAVE_LIMIT_MS
        while (true) {
            val shownError = errors.firstOrNull { page.getByText(it).count() > 0 }
            if (shownError != null) {
                screenshot("save-failed")
                fail("Saving the workout failed: the app shows \"$shownError\"")
            }
            val saved = logWorkout.count() > 0 &&
                days.count() > 0 &&
                savingMark.count() == 0 &&
                page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(WorkoutTexts.SAVE_WORKOUT)).count() == 0
            if (saved) return
            if (System.currentTimeMillis() > deadline) {
                screenshot("save-not-finished")
                fail("Saving the workout did not finish in ${SAVE_LIMIT_MS / 1000} s: \"${WorkoutTexts.LOG_WORKOUT}\" can't be pressed")
            }
            page.waitForTimeout(200.0)
        }
    }

    /** The text and the accessibility label of the message are both shown (DES-001 §3.1). */
    fun seeMessage(key: String) {
        val value = Messages[key]
        page.getByText(value).first().waitFor()
        page.getByLabel(value).first().waitFor()
    }

    /** Ticks the privacy-notice box by clicking its text with the mouse: the canvas has no DOM checkbox to check(). */
    fun tickPrivacyNotice() = page.getByText(Texts.PRIVACY_NOTICE, Page.GetByTextOptions().setExact(false)).clickByMouse()

    /**
     * Signs up through the sign-up form (the privacy notice accepted), enters [email]'s newest code on the code entry, and waits
     * until the signed-in screen shows, so the account is verified when it returns (FLC-007, Q-TASK-29-7).
     */
    suspend fun signUpAndVerify(accounts: Accounts, email: String, password: String) {
        signUp(email, password)
        val code = accounts.awaitCode(email, CodeKind.VERIFY, previous = null)
        fill(Texts.CODE, code.code)
        click(Texts.VERIFY)
        seeSignedIn()
    }

    fun signUp(email: String, password: String) {
        click(Texts.SIGN_UP) // from the login screen to the sign-up form
        // The accessibility tree follows the canvas a moment later: until then "Email" and "Password" are the login screen's
        // fields, and what is typed into them is lost. The privacy notice is only on the sign-up form (as WebApp.signUp waits).
        page.getByText(Texts.PRIVACY_NOTICE, Page.GetByTextOptions().setExact(false)).first().waitFor()
        screenshot("sign-up-form")
        fill(Texts.EMAIL, email)
        fill(Texts.PASSWORD, password)
        tickPrivacyNotice()
        screenshot("sign-up-filled")
        click(Texts.SIGN_UP)
        // No wait for a screen here: with an email that has an account the form stays open with an error (the account-exists message).
        screenshot("sign-up-submitted")
    }

    /**
     * Logs in from the login screen as the test's fixed account (FLC-046), prepared first, and waits until the signed-in screen
     * shows: the Given "a verified user with no data, logged in" without a new sign-up.
     */
    suspend fun logInAsFixed(accounts: Accounts, email: String, password: String) {
        accounts.prepareFixed(email, password)
        seeLoginScreen()
        logIn(email, password)
        seeSignedIn()
    }

    fun logIn(email: String, password: String) {
        fill(Texts.EMAIL, email)
        fill(Texts.PASSWORD, password)
        click(Texts.LOG_IN)
    }

    /** Signed in (DES-002 D-5): the navigation bar's "Profile" entry is shown; waits for it to appear. */
    fun seeSignedIn() {
        page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(Texts.PROFILE)).first().waitFor()
    }

    /** Not signed in: the login screen is shown, with no navigation entry. */
    fun seeNotSignedIn() {
        seeLoginScreen()
        assertNoNavigation()
    }

    /** No navigation entry is shown, as every signed-in screen has: nobody is logged in, whichever screen this is. */
    fun assertNoNavigation() =
        page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(Texts.PROFILE)).waitForNone("a navigation entry")

    /** Signs out: "Log out" is on Profile (DES-002 D-5, Q-1), so "Profile" is chosen first. */
    fun signOut() {
        seeSignedIn()
        click(Texts.PROFILE)
        // "Delete account" needs the profile: once it is shown, "Log out" has stopped moving (FLC-041).
        page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(AccountTexts.DELETE_ACCOUNT)).first().waitFor()
        click(LOG_OUT_TEXT)
    }

    /** The browser window size in pixels (TC-6.1.1 uses 1280 × 800). */
    fun setWindowSize(width: Int, height: Int) = page.setViewportSize(width, height)

    /** The title of the browser tab (TC-9.2.1). */
    fun tabTitle(): String = page.title()

    /** The exact name: the notice step's "Already have an account? Log in with your email" contains it too (TC-5.5.1). */
    fun seeLoginScreen() = page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(Texts.LOG_IN).setExact(true)).first().waitFor()

    /**
     * "The user closes the tab and opens the app again" (ARCH-005 D-5): the tab is closed and a new one opens the web app, in the
     * same browser, so local storage stays and the session, which ends with the tab, does not. The login screen shows.
     */
    fun closeTabAndOpenAgain() {
        closeTab()
        openAppInNewTab()
    }

    /** The first half of [closeTabAndOpenAgain]: the tab is closed, and the visitor has none until [openAppInNewTab]. */
    fun closeTab() = page.close()

    /** The second half of [closeTabAndOpenAgain]: a new tab opens the web app; the login screen shows (the session ended with the tab). */
    fun openAppInNewTab() {
        page = openFirstScreen()
        seeLoginScreen()
    }

    /** [closeTabAndOpenAgain], then a new log-in to the same account; returns when the signed-in screen shows. */
    fun closeTabAndLogInAgain(email: String, password: String) {
        closeTabAndOpenAgain()
        logIn(email, password)
        seeSignedIn()
    }

    /**
     * Starts the visit again in a browser context whose time zone is [zoneId] (Playwright's `timezoneId`, which works in every
     * browser, unlike Chromium's DevTools call it replaces). Only for a visitor who has not signed in yet: the state is dropped.
     */
    fun restartInTimeZone(zoneId: String) {
        context.close()
        context = newBrowserContext(browser, zoneId)
        page = openFirstScreen()
    }

    override fun close() = context.close()
}

private const val LOG_OUT_TEXT = "Log out"
private const val NAVIGATION_BAR = "Navigation bar"

/** The browsers the release matrix names (FLC-013): the Gradle property acceptance.browser reaches the tests as a system property. */
private val selectedBrowser: String = System.getProperty("acceptance.browser") ?: "chromium"

/** Launches the browser of acceptance.browser (default chromium); msedge is Chromium with the Edge channel (FLC-013). */
fun launchSelectedBrowser(playwright: Playwright): Browser = when (selectedBrowser) {
    "chromium" -> playwright.chromium().launch()
    "msedge" -> playwright.chromium().launch(BrowserType.LaunchOptions().setChannel("msedge"))
    "firefox" -> playwright.firefox().launch()
    "webkit" -> playwright.webkit().launch()
    else -> error("acceptance.browser must be chromium, firefox, webkit or msedge, not $selectedBrowser")
}

/** A browser context; in the time zone [zoneId], or else in acceptance.timeZone when that is set (NFR-10), else the machine's. */
private fun newBrowserContext(browser: Browser, zoneId: String?): BrowserContext {
    val zone = zoneId ?: System.getProperty("acceptance.timeZone")
    return browser.newContext(Browser.NewContextOptions().apply { if (zone != null) setTimezoneId(zone) })
}

/** Runs an e2e test with its own accounts and browser; every test user is removed at the end (TST-001 test_data). */
fun e2eTest(caseId: String, block: suspend (Accounts, (String) -> Visitor) -> Unit): Unit = runBlocking {
    if (DevStack.WEB_APP_URL.isEmpty()) fail("the dev stack is not configured (acceptance.webAppUrl); the e2e level runs only against dev")
    Playwright.create().use { playwright ->
        val browser = launchSelectedBrowser(playwright)
        val visitors = mutableListOf<Visitor>()
        Accounts(caseId).use { accounts ->
            try {
                withTimeout(10.minutes) { block(accounts) { id -> Visitor(id, browser).also { visitors += it } } }
            } catch (e: Throwable) {
                // The screen each visitor was on when the case failed, next to its other screenshots (FLC-015)
                visitors.forEach { visitor -> runCatching { visitor.screenshot("failed") } }
                throw e
            } finally {
                visitors.forEach { it.close() }
            }
        }
    }
}
