package io.github.tbgardner.fitness.acceptance.e2eprod.support

import com.microsoft.playwright.Browser
import com.microsoft.playwright.BrowserContext
import com.microsoft.playwright.BrowserType
import com.microsoft.playwright.Page
import com.microsoft.playwright.Playwright
import com.microsoft.playwright.options.AriaRole
import java.io.File
import java.nio.file.Path

/*
 * The headless browser of the e2e-prod level (PLAN-003/TASK-5): it opens the login screen and /privacy and looks at what is shown.
 * It never signs in, types nothing and sends no data. The browser is acceptance.browser (default chromium; the release matrix runs
 * all four against the prod address, TC-1.1.1). Against the stand-in only Chromium is supported: it takes the flags that lead the
 * prod host names to the stand-in.
 */

private val selectedBrowser: String = System.getProperty("acceptance.browser") ?: "chromium"

/** True when the chosen browser can open the stand-in (see above): a test that starts its own stand-in skips the others. */
fun browserReachesStandIn(): Boolean = selectedBrowser in setOf("chromium", "msedge")

private fun launch(playwright: Playwright, target: ProdTarget): Browser {
    val chromium = BrowserType.LaunchOptions().setArgs(target.chromiumArgs())
    check(target.chromiumArgs().isEmpty() || browserReachesStandIn()) {
        "against the stand-in only chromium (or msedge) runs; acceptance.browser is $selectedBrowser"
    }
    return when (selectedBrowser) {
        "chromium" -> playwright.chromium().launch(chromium)
        "msedge" -> playwright.chromium().launch(chromium.setChannel("msedge"))
        // As in the e2e level (Journey.kt): the login screen draws with WebGL, which Firefox needs a window for on GitHub's machines.
        "firefox" -> playwright.firefox().launch(
            BrowserType.LaunchOptions()
                .setHeadless(!System.getProperty("acceptance.headed").toBoolean())
                .setFirefoxUserPrefs(mapOf("webgl.disabled" to false, "webgl.force-enabled" to true)),
        )
        "webkit" -> playwright.webkit().launch()
        else -> error("acceptance.browser must be chromium, firefox, webkit or msedge, not $selectedBrowser")
    }
}

/** A page of the headless browser with screenshots saved per case in build/evidence/<case-id>/. */
class ProdPage(private val caseId: String, private val page: Page) {
    /** Opens [url] and waits for the page to load. Returns the status of the document request. */
    fun open(url: String): Int = checkNotNull(page.navigate(url)) { "no document answer from $url" }.status()

    /** The address the page shows now. */
    fun address(): String = page.url()

    /** True once the login screen's "Log in" button is shown. */
    fun seesLoginScreen(): Boolean {
        page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName("Log in")).first().waitFor()
        return true
    }

    /** True once a heading with [text] is shown. */
    fun seesHeading(text: String): Boolean {
        page.getByRole(AriaRole.HEADING, Page.GetByRoleOptions().setName(text)).first().waitFor()
        return true
    }

    /** True once a level-1 heading is shown (structure only, so a change of the page's words doesn't break the harness). */
    fun seesHeading(level: Int): Boolean {
        page.getByRole(AriaRole.HEADING, Page.GetByRoleOptions().setLevel(level)).first().waitFor()
        return true
    }

    /** True when a "Log in" button is on the page now (the web app's login screen; the home page has none). Waits for nothing. */
    fun hasLoginButton(): Boolean = page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName("Log in")).count() > 0

    /** What the page shows now: its text, pictures (address and text alternative), links (text and address) and "Get started" elements. */
    fun snapshot(): PageSnapshot {
        val images = page.locator("img").all().map { (it.getAttribute("src") ?: "") to (it.getAttribute("alt") ?: "") }
        val links = page.locator("a").all().map { it.innerText().trim() to (it.getAttribute("href") ?: "") }
        val getStarted = page.getByText("Get started").all().map { it.innerText().trim() to (it.getAttribute("href") ?: "") }
        return PageSnapshot(page.locator("body").innerText(), images, links, getStarted)
    }

    /** The screenshot of the page, saved as build/evidence/<case-id>/<name>.png. */
    fun screenshot(name: String) {
        val dir = File(System.getProperty("acceptance.evidenceDir") ?: "build/evidence", caseId).apply { mkdirs() }
        page.screenshot(Page.ScreenshotOptions().setPath(Path.of(dir.absolutePath, "$name.png")))
    }
}

/** Runs [block] with a fresh headless browser page on the current target, and closes the browser. */
fun <T> prodBrowser(caseId: String, target: ProdTarget = ProdTarget.current, block: (ProdPage) -> T): T =
    Playwright.create().use { playwright ->
        launch(playwright, target).use { browser ->
            val context: BrowserContext = browser.newContext()
            context.use { block(ProdPage(caseId, it.newPage())) }
        }
    }

/**
 * True when [body] holds the web app's login screen: a "Log in" button. The web app is recognised by its login screen, never by a
 * script in the page, because the home page has a script and a "Log in" link too (PLAN-007/TASK-5, ARCH-007 §13). CloudFront's own
 * redirect page and the home page have no such button.
 */
fun showsLoginScreen(body: String): Boolean =
    Regex("<button\\b[^>]*>\\s*Log in\\s*</button>", RegexOption.IGNORE_CASE).containsMatchIn(body)

/**
 * True when [body] is a page of the web app (F-1 of REV-TASK-5-r1): its login screen's "Log in" button (the stand-in's page), or its
 * entry script, `<script src="app.js">`, which is all the real index.html has (app/src/wasmJsMain/resources/index.html). The home
 * page's inline script has no `src` and its "Log in" is a link, so neither matches.
 */
fun servesWebApp(body: String): Boolean =
    showsLoginScreen(body) || Regex("<script\\b[^>]*\\bsrc\\s*=\\s*\"[^\"]*\\bapp\\.js\"", RegexOption.IGNORE_CASE).containsMatchIn(body)

/** What a page shows (PLAN-007/TASK-21): its visible text, its pictures as (src, alt), its links as (text, href) and its "Get started" elements. */
data class PageSnapshot(
    val text: String,
    val images: List<Pair<String, String>>,
    val links: List<Pair<String, String>>,
    val getStarted: List<Pair<String, String>>,
)
