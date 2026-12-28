package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.BrowserContext
import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.Playwright
import com.microsoft.playwright.Request
import com.microsoft.playwright.options.AriaRole
import com.microsoft.playwright.options.LoadState
import io.github.tbgardner.fitness.acceptance.DevStack
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.util.Collections
import java.util.regex.Pattern
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/*
 * How the browser e2e cases of the home page (PLAN-007/TASK-18, TST-007 e2e; CP-007/US-1, US-2, US-3, US-6) look at the site. The
 * cases' prod addresses are read as the address of the stack under test (TST-007 strategy): the home page is at DevStack.WEB_APP_URL,
 * `/about` under it, the web app at DevStack.APP_URL (ARCH-007 §3.1). The words are those of ARCH-007 §3.2 and UXD-007 §5.
 */
object HomePageTexts {
    /** The part of the home page that says what Fiare is (CP-007/US-1.AC-2); the page's own words (web/about/about.html). */
    const val WHAT_IT_IS = "workout log for people who lift weights"

    /** The heading of the part about the account (ARCH-007 §3.2). */
    const val YOUR_ACCOUNT = "Your account"

    /** The link to the privacy notice at the bottom (ARCH-007 §3.2). */
    const val PRIVACY_NOTICE_LINK = "Privacy notice"

    /** The contact address, a link at the bottom (ARCH-007 §3.2). */
    const val CONTACT = "contact@fiare.app"

    /** The name of the wordmark, a picture of the name, not one of the three app pictures. */
    const val WORDMARK = "Fiare"
}

/** The home page's address: the web address of the stack under test, without a closing slash. */
fun homeAddress(): String = DevStack.WEB_APP_URL.trimEnd('/')

/** The address of `/about`. */
fun aboutAddress(): String = homeAddress() + "/about"

/** The host of the site under test: the only host a page of it may ask (CP-007/NFR-3). */
fun siteHost(): String = URI(DevStack.WEB_APP_URL).host

/** The directory the evidence of a case is saved in (build/evidence/<case-id>/, like [Visitor.screenshot]). */
private fun evidenceDir(caseId: String): File =
    File(System.getProperty("acceptance.artifactsDir") ?: "build/evidence", caseId).also { it.mkdirs() }

/** The link or button "Get started" of [page]. */
fun getStarted(page: Page): Locator = page.getByRole(AriaRole.LINK, Page.GetByRoleOptions().setName(HomeTexts.GET_STARTED))
    .or(page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(HomeTexts.GET_STARTED)))

/**
 * The three app pictures of [page]: every picture but the wordmark, which is a picture of the name. They are found by their role and
 * their text alternative, not by an implementation name.
 */
fun appPictures(page: Page): List<Locator> =
    page.getByRole(AriaRole.IMG).all().filter { picture -> picture.textAlternative() != HomePageTexts.WORDMARK }

/** The text alternative of a picture. */
fun Locator.textAlternative(): String = (evaluate("e => e.getAttribute('alt') ?? e.getAttribute('aria-label') ?? ''") as String?).orEmpty()

/**
 * The home page is complete in [page]: its text (what Fiare is, "Your account"), its button and links, and its three app pictures,
 * each loaded (CP-007/US-1.AC-2, US-1.AC-3, US-1.AC-4). Waits for the text; the pictures are read once they are there.
 */
fun assertHomePageComplete(page: Page) {
    getStarted(page).first().waitFor()
    page.getByText(HomePageTexts.WHAT_IT_IS, Page.GetByTextOptions().setExact(false)).first().waitFor()
    assertTrue(page.title().contains("Fiare"), "the page names Fiare: its title is \"${page.title()}\"")
    assertEquals(
        1,
        page.getByRole(AriaRole.IMG, Page.GetByRoleOptions().setName(HomePageTexts.WORDMARK).setExact(true)).count(),
        "the name Fiare is shown",
    )
    assertTrue(
        page.getByText(HomePageTexts.YOUR_ACCOUNT, Page.GetByTextOptions().setExact(true)).count() > 0,
        "\"${HomePageTexts.YOUR_ACCOUNT}\" is shown",
    )
    val privacy = page.getByRole(AriaRole.LINK, Page.GetByRoleOptions().setName(HomePageTexts.PRIVACY_NOTICE_LINK).setExact(true))
    assertTrue(privacy.count() > 0, "the privacy notice is linked")
    assertTrue(
        (privacy.first().getAttribute("href") ?: "").trimEnd('/').endsWith("/privacy"),
        "the privacy notice link leads to /privacy",
    )
    assertEquals(
        1,
        page.getByRole(AriaRole.LINK, Page.GetByRoleOptions().setName(HomePageTexts.CONTACT).setExact(true)).count(),
        "the contact address ${HomePageTexts.CONTACT} is linked",
    )
    val pictures = appPictures(page)
    assertEquals(3, pictures.size, "there are three app pictures")
    pictures.forEach { picture ->
        picture.scrollIntoViewIfNeeded()
        val loaded = picture.evaluate("e => e.complete === undefined ? true : (e.complete && e.naturalWidth > 0)") as Boolean
        assertTrue(loaded, "the picture \"${picture.textAlternative()}\" is shown")
    }
}

/**
 * A fresh browser on the home page's site: an empty cache, no cookies, no login, one tab with the list of pages it went through and
 * of its requests ([Tab]). Its window is [width] px wide. Closed with [close]; make it with [homeBrowser].
 */
class HomeBrowser internal constructor(private val caseId: String, private val playwright: Playwright, width: Int, javaScript: Boolean) :
    AutoCloseable {
    private val profile: Path = Files.createTempDirectory("e2e-home-profile-")
    private val context: BrowserContext = launchProfile(playwright, profile, null, javaScript)
    val page: Page = context.pages().firstOrNull() ?: context.newPage()
    val tab: Tab
    private val finished = Collections.synchronizedList(mutableListOf<Request>())
    private var shots = 0

    init {
        page.setViewportSize(width, WINDOW_HEIGHT)
        // The trail and the log are attached before the first request.
        tab = Tab(page)
        page.onRequestFinished { finished += it }
    }

    /** Opens [address] in the browser's tab and waits for the page to load. */
    fun open(address: String) {
        page.navigate(address)
        page.waitForLoadState(LoadState.LOAD)
    }

    /**
     * "Scrolls to the end, until all three app pictures are shown": the page is scrolled down half a window at a time, then the
     * pictures are waited for and the network is left to settle.
     */
    fun scrollToEnd() {
        repeat(MAX_SCROLL_STEPS) {
            val atEnd = page.evaluate(
                "() => { window.scrollBy(0, Math.max(200, window.innerHeight / 2));" +
                    " return window.scrollY + window.innerHeight >= document.documentElement.scrollHeight - 1; }",
            ) as Boolean
            page.waitForTimeout(STEP_PAUSE_MS)
            if (atEnd) return@repeat
        }
        page.waitForFunction("() => [...document.images].every(i => i.complete && i.naturalWidth > 0)")
        page.waitForLoadState(LoadState.NETWORKIDLE)
    }

    /** What the browser received for the page so far, in bytes: the headers and the bodies of every answer, as they were sent (1 MB is 1,000,000). */
    fun bytesReceived(): Long = finished.toList().sumOf { request ->
        val sizes = request.sizes()
        maxOf(0L, sizes.responseHeadersSize.toLong()) + maxOf(0L, sizes.responseBodySize.toLong())
    }

    /** The addresses of everything the browser downloaded for the page. */
    fun downloadedAddresses(): List<String> = finished.toList().map { it.url() }

    /** The cookies the browser holds now, whoever set them. */
    fun cookies(): List<String> = context.cookies().map { it.name }

    /** Every address the page asked for, whether or not it was answered (the network log of the tab). */
    fun requestedAddresses(): List<String> = tab.requestLog().all().map { it.url }

    fun screenshot(what: String) {
        page.screenshot(Page.ScreenshotOptions().setPath(File(evidenceDir(caseId), "${++shots}-$what.png").toPath()).setFullPage(true))
    }

    override fun close() {
        try {
            context.close()
        } finally {
            profile.toFile().deleteRecursively()
            playwright.close()
        }
    }

    private companion object {
        const val WINDOW_HEIGHT = 900
        const val MAX_SCROLL_STEPS = 60
        const val STEP_PAUSE_MS = 60.0
    }
}

/** Runs [block] with a fresh browser [width] px wide; a screenshot of the page is saved when the case fails. */
fun homeBrowser(caseId: String, width: Int = 1280, javaScript: Boolean = true, block: (HomeBrowser) -> Unit) {
    if (DevStack.WEB_APP_URL.isEmpty()) fail("the dev stack is not configured (acceptance.webAppUrl); the e2e level runs only against dev")
    val browser = HomeBrowser(caseId, Playwright.create(), width, javaScript)
    browser.use {
        try {
            block(it)
        } catch (e: Throwable) {
            runCatching { it.screenshot("failed") }
            throw e
        }
    }
}

/**
 * "Cannot be read without scrolling sideways, and no text or picture is cut off at the side": the page is no wider than the window,
 * scrolling to the right moves nothing, and every shown element lies inside the window's width.
 */
fun assertReadableWithoutScrollingSideways(page: Page, width: Int) {
    page.waitForLoadState(LoadState.LOAD)
    @Suppress("UNCHECKED_CAST")
    val report = page.evaluate(
        """() => {
            const window_ = document.documentElement.clientWidth;
            window.scrollTo(100000, 0);
            const moved = window.scrollX;
            window.scrollTo(0, 0);
            const cut = [...document.body.querySelectorAll('*')].filter((e) => {
                if (e.closest('svg') && e.tagName.toLowerCase() !== 'svg') return false;
                const r = e.getBoundingClientRect();
                if (r.width === 0 || r.height === 0) return false;
                const s = getComputedStyle(e);
                if (s.display === 'none' || s.visibility === 'hidden') return false;
                return r.left < -0.5 || r.right > window.innerWidth + 0.5;
            }).map((e) => e.tagName.toLowerCase() + ' "' + (e.getAttribute('alt') || e.textContent || '').trim().slice(0, 40) + '"');
            return { pageWidth: document.documentElement.scrollWidth, windowWidth: window_, moved: moved, cut: cut };
        }""",
    ) as Map<String, Any?>
    val pageWidth = (report["pageWidth"] as Number).toInt()
    val windowWidth = (report["windowWidth"] as Number).toInt()
    assertTrue(pageWidth <= windowWidth, "the page is $pageWidth px wide in a window $windowWidth px wide ($width px asked for)")
    assertEquals(0, (report["moved"] as Number).toInt(), "scrolling to the right moves the page")
    val cut = report["cut"] as List<*>
    assertTrue(cut.isEmpty(), "something is cut off at the side: $cut")
}

/**
 * The automated WCAG 2.1 AA scan (axe-core, the files under resources/axe-core) of the whole page: its violations, each as the rule,
 * its help text and the number of places. The script is evaluated in the page directly, not added as a tag, so that the page's
 * content security policy (CP-007/NFR-3) does not stop it.
 */
fun wcagViolations(page: Page): List<String> {
    val source =
        HomePageTexts::class.java.getResource("/axe-core/axe.min.js")?.readText() ?: fail("axe-core is missing from the test resources")
    page.evaluate(source)
    @Suppress("UNCHECKED_CAST")
    val found = page.evaluate(
        """async () => {
            const result = await axe.run(document, { runOnly: { type: 'tag', values: ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'] } });
            return result.violations.map((v) => v.id + ' (' + v.help + '): ' + v.nodes.length + ' place(s), first ' + v.nodes[0].target.join(' '));
        }""",
    ) as List<String>
    return found
}

/**
 * The page shown now is `/about` and stays so: "Get started" is there, the address is the `/about` address after the page settled,
 * and the tab never went to the app's address (CP-007/US-6.AC-1: without a login and without leading to another address).
 */
fun Visitor.seeAboutPageStaysAtItsAddress() {
    getStarted(page).first().waitFor()
    page.waitForLoadState(LoadState.LOAD)
    page.waitForTimeout(ABOUT_SETTLE_MS)
    assertEquals(aboutAddress(), page.url().trimEnd('/'), "the page is shown at the /about address")
    assertNoNavigation()
    val onTheWay = tab.pages().map { it.address }.filter {
        it.startsWith(DevStack.APP_URL.trimEnd('/') + "/") ||
            it.trimEnd('/') == DevStack.APP_URL.trimEnd('/')
    }
    assertTrue(onTheWay.isEmpty(), "the tab did not lead to another address, but went through $onTheWay")
    assertEquals(
        0,
        page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(Texts.LOG_IN).setExact(true)).count(),
        "no login is asked for",
    )
}

private const val ABOUT_SETTLE_MS = 1_000.0

/** One day of the calendar and what it shows: the dot of [workout], or nothing at all. */
data class CalendarDay(val isoDate: String, val workout: DotWorkout?)

/**
 * The calendar (which opens on the current month) shows each of [days]: the dot of its workout, or no dot when the day has none.
 * The months are visited from the current one back, so that days in two months are both read.
 */
fun Visitor.seeCalendarDays(days: List<CalendarDay>) {
    seeCalendarAtAppAddress()
    val today = java.time.LocalDate.parse(today())
    var shown = java.time.YearMonth.from(today)
    for (day in days.sortedByDescending { it.isoDate }) {
        val month = java.time.YearMonth.from(java.time.LocalDate.parse(day.isoDate))
        while (shown > month) {
            click(HistoryTexts.PREVIOUS_MONTH)
            shown = shown.minusMonths(1)
            dayCellOf(shown.atDay(1).toString()).first().waitFor()
        }
        if (day.workout != null) {
            seeDotInside(day.isoDate, day.workout.dot)
        } else {
            val cell = dayCellOf(day.isoDate).first()
            cell.waitFor()
            val label = cell.getAttribute("aria-label").orEmpty()
            assertTrue(!label.contains("dot"), "${day.isoDate} shows no workout, but its cell says \"$label\"")
        }
    }
}

/** Opens the day [isoDate] of the calendar and waits for its workouts to be listed, with [exercise] among them. */
fun Visitor.openTheDaysWorkout(isoDate: String, exercise: String) {
    click(Texts.CALENDAR)
    dayCellOf(isoDate).first().clickByMouse()
    dayPanel().waitFor()
    page.getByText(exercise, Page.GetByTextOptions().setExact(true)).first().waitFor()
}

/** The tokens, the addresses and the requests of a login: what [LoginTrace] records while a visitor logs in, works and logs out. */
class LoginTrace(private val visitor: Visitor) {
    private class Sent(val url: String, val method: String, val headers: Map<String, String>, val body: String)

    private val sent = Collections.synchronizedList(mutableListOf<Sent>())
    private val consoleLines = Collections.synchronizedList(mutableListOf<String>())
    private val tokens = Collections.synchronizedSet(linkedSetOf<String>())
    private val secrets = Collections.synchronizedSet(linkedSetOf<String>())

    init {
        visitor.page.onRequest { request ->
            sent += Sent(request.url(), request.method(), request.headers(), runCatching { request.postData() }.getOrNull().orEmpty())
        }
        visitor.page.onConsoleMessage { consoleLines += it.text() }
        visitor.page.onPageError { consoleLines += it }
    }

    /** A value that must not leave the app except to the sign-in service and the API, such as the password typed in. */
    fun watchSecret(value: String) {
        secrets += value
    }

    /** Reads what the web keeps of the login now (the refresh token) and what the API was sent (the access token), to look for later. */
    fun noteTokens() {
        val refresh = visitor.page.evaluate("localStorage.getItem('fitness.auth.refreshToken')") as String?
        if (!refresh.isNullOrBlank()) tokens += refresh
        synchronized(sent) {
            sent.mapNotNull {
                it.headers["authorization"]
            }.map { it.removePrefix("Bearer ").trim() }.filter { it.length >= MIN_TOKEN }.forEach {
                tokens +=
                    it
            }
        }
    }

    /** Every page address of the tab, from its first page to the one shown now. */
    private fun addresses(): List<String> = (visitor.tab.pages().map { it.address } + visitor.page.url()).distinct()

    /**
     * No page address and no line of the browser's console holds a token of the login. The `code` in the sign-in domain's
     * `/oauth2/idpresponse` address is the provider's code to Cognito, not a token of the login (TC-3.2.2): the look of a token (a
     * JWT) is searched for without its value, everything else in the full address.
     */
    fun assertNoTokenInAddressesOrLogs() {
        noteTokens()
        assertTrue(tokens.isNotEmpty(), "the login left a token to look for")
        val named = Regex("""[?#&;](access_|id_|refresh_)?token=""", RegexOption.IGNORE_CASE)
        val jwt = Regex("""eyJ[\w-]{8,}\.[\w-]{8,}\.""")
        val pageAddress = "page address"
        for ((what, lines) in listOf(pageAddress to addresses(), "line of the console" to consoleLines.toList())) {
            for (line in lines) {
                val decoded = urlDecoded(line)
                val searchedForJwt =
                    if (what == pageAddress) withoutProviderCode(line).let { listOf(it, urlDecoded(it)) } else listOf(line)
                assertTrue(
                    tokens.none {
                        line.contains(it) || decoded.contains(it)
                    },
                    "a $what holds a token of the login: ${shorten(line)}",
                )
                assertTrue(
                    !named.containsMatchIn(line) && searchedForJwt.none { jwt.containsMatchIn(it) },
                    "a $what looks like a token of the login: ${shorten(line)}",
                )
            }
        }
    }

    private fun urlDecoded(line: String) = runCatching { java.net.URLDecoder.decode(line, Charsets.UTF_8) }.getOrDefault(line)

    /** [address] without the value of its `code` parameter when it is the sign-in domain's `/oauth2/idpresponse`, else unchanged. */
    private fun withoutProviderCode(address: String): String {
        val uri = runCatching { URI(address) }.getOrNull() ?: return address
        val isProviderReturn = uri.host == URI("https://" + DevStack.AUTH_DOMAIN).host && uri.path == "/oauth2/idpresponse"
        return if (isProviderReturn) address.replaceFirst(Regex("""^([^?#]*\?(?:[^#&]*&)*?code=)[^&#]*"""), "$1") else address
    }

    /**
     * What carries the login (an Authorization header, or a token or a watched secret in the address or the body) goes only to the sign-in
     * service (Cognito, or the stack's sign-in domain) and the API, and only over HTTPS. The local stand-in is plain HTTP on 127.0.0.1,
     * which never leaves the machine: only there is HTTP accepted.
     */
    fun assertLoginSentOnlyToSignInServiceAndApi() {
        noteTokens()
        val api = URI(DevStack.API_URL).host
        val signIn = URI("https://" + DevStack.AUTH_DOMAIN).host
        val carrying =
            synchronized(sent) {
                sent.filter { s ->
                    s.headers.containsKey("authorization") ||
                        (tokens + secrets).any { s.url.contains(it) || s.body.contains(it) }
                }
            }
        assertTrue(carrying.isNotEmpty(), "the login was sent somewhere")
        for (s in carrying) {
            val uri = URI(s.url)
            val host = uri.host.orEmpty()
            val allowed = host == api || host == signIn || (host.startsWith("cognito-idp.") && host.endsWith(".amazonaws.com"))
            assertTrue(allowed, "the login was sent to $host (${s.method}), not to the sign-in service or the API")
            assertTrue(uri.scheme == "https" || host == LOOPBACK, "the login was sent over ${uri.scheme} to $host")
        }
        val toApi = carrying.count { URI(it.url).host == api }
        assertTrue(toApi > 0, "the login was sent to the API address ${DevStack.API_URL}")
    }

    private fun shorten(line: String) = if (line.length > MAX_SHOWN) line.take(MAX_SHOWN) + "..." else line

    private companion object {
        const val MIN_TOKEN = 20
        const val MAX_SHOWN = 80
        const val LOOPBACK = "127.0.0.1"
    }
}

/** A word list used to see that an error says nothing about which field was wrong or that an account is missing (CP-007/US-3.AC-7). */
val ACCOUNT_REVEALING_WORDS: Pattern = Pattern.compile(
    "(doesn't|does not|do not|not) exist|no account|not found|unknown|email (is|was) (wrong|incorrect|not)|password (is|was) (wrong|incorrect)",
    Pattern.CASE_INSENSITIVE,
)
