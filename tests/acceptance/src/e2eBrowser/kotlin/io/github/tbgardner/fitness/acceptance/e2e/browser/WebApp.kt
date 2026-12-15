package io.github.tbgardner.fitness.acceptance.e2e.browser

import com.microsoft.playwright.Browser
import com.microsoft.playwright.BrowserContext
import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.Playwright
import com.microsoft.playwright.options.AriaRole
import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.acceptance.e2e.support.clickByMouse
import io.github.tbgardner.fitness.acceptance.e2e.support.launchSelectedBrowser
import java.io.File
import java.nio.file.Paths
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.assertTrue

/**
 * The texts of the screens that SPEC-001 gives, and the labels of the form fields and buttons that it does not give
 * (PLAN-001/TASK-16 Q-TASK-16-1: proposals until the screen tasks answer). Auth messages are never written here: they are the
 * value of their string resource (DES-001 §3.1 "Message resources"), see [Messages].
 */
object ScreenText {
    const val LOG_IN = "Log in"
    const val VERIFY_YOUR_EMAIL = "Verify your email"
    const val EMAIL_FIELD = "Email"
    const val PASSWORD_FIELD = "Password"
    const val CODE_FIELD = "Code"
    const val VERIFY_BUTTON = "Verify"
    const val SIGN_UP_BUTTON = "Sign up"
    const val PRIVACY_NOTICE_CHECKBOX = "privacy notice"
}

private const val LOG_OUT_TEXT = "Log out"
private const val PROFILE_TEXT = "Profile"
private const val NAVIGATION_BAR = "Navigation bar"

/** The value of an auth message's string resource (DES-001 §3.1), read from the app's resource file in the repository. */
object Messages {
    private val values: Map<String, String> by lazy {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        var file: File? = null
        while (dir != null && file == null) {
            file = File(dir, "app/src/commonMain/composeResources/values/strings.xml").takeIf { it.isFile }
            dir = dir.parentFile
        }
        val strings = checkNotNull(file) { "the app's string resources were not found" }
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(strings).getElementsByTagName("string")
        (0 until nodes.length).associate { i ->
            val node = nodes.item(i)
            node.attributes.getNamedItem("name").nodeValue to node.textContent.replace("\\'", "'").replace("\\\"", "\"")
        }
    }

    fun value(key: String): String = checkNotNull(values[key]) { "no string resource $key" }
}

/** Saves a screenshot per case in build/evidence/<case-id>/ (or in the folder of acceptance.artifactsDir). */
internal fun evidenceFolder(caseId: String): File {
    val root = System.getProperty("acceptance.artifactsDir")?.let { File(it).resolve("evidence") } ?: File("build/evidence")
    return root.resolve(caseId).also { it.mkdirs() }
}

/** One browser with the web app of the dev stack (DevStack.WEB_APP_URL), driven with Playwright by what a user sees. */
class WebApp : AutoCloseable {
    private val playwright = Playwright.create()
    private val browser: Browser = launchSelectedBrowser(playwright)
    private val context: BrowserContext = browser.newContext()
    var page: Page = context.newPage()
        private set

    fun open() {
        page.navigate(DevStack.WEB_APP_URL)
    }

    /** "The page is reloaded". */
    fun reload() {
        page.reload()
    }

    /** "The tab is closed and the web app opened in a new tab". */
    fun reopenInNewTab() {
        page.close()
        page = context.newPage()
        open()
    }

    private fun field(label: String): Locator = page.getByLabel(label).first()

    fun type(label: String, value: String) = field(label).fill(value)

    fun press(text: String) {
        page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(text)).clickByMouse()
    }

    fun signUp(email: String, password: String) {
        press(ScreenText.SIGN_UP_BUTTON) // from the login screen to the sign-up form
        // The accessibility tree follows the canvas a moment later: until then "Email" is still the login screen's field, and
        // what is typed into it is lost. The privacy notice is only on the sign-up form.
        page.getByText(ScreenText.PRIVACY_NOTICE_CHECKBOX).first().waitFor()
        type(ScreenText.EMAIL_FIELD, email)
        type(ScreenText.PASSWORD_FIELD, password)
        page.getByText(ScreenText.PRIVACY_NOTICE_CHECKBOX).clickByMouse()
        press(ScreenText.SIGN_UP_BUTTON)
        field(ScreenText.CODE_FIELD).waitFor()
    }

    fun chooseVerifyYourEmail() {
        page.getByText(ScreenText.VERIFY_YOUR_EMAIL, Page.GetByTextOptions().setExact(true)).clickByMouse()
        // Return once the form is there, as in signUp: the login screen has an "Email" field too, the "Code" field only the form.
        field(ScreenText.CODE_FIELD).waitFor()
    }

    fun enterEmailAndCode(email: String, code: String) {
        type(ScreenText.EMAIL_FIELD, email)
        type(ScreenText.CODE_FIELD, code)
        press(ScreenText.VERIFY_BUTTON)
    }

    fun enterCode(code: String) {
        type(ScreenText.CODE_FIELD, code)
        press(ScreenText.VERIFY_BUTTON)
    }

    fun logIn(email: String, password: String) {
        type(ScreenText.EMAIL_FIELD, email)
        type(ScreenText.PASSWORD_FIELD, password)
        press(ScreenText.LOG_IN)
    }

    /** The text and the accessibility label of the message with the string resource [key] are shown. */
    fun assertMessage(key: String) {
        val value = Messages.value(key)
        page.getByText(value, Page.GetByTextOptions().setExact(true)).first().waitFor()
        page.getByLabel(value, Page.GetByLabelOptions().setExact(true)).first().waitFor()
    }

    private fun loginButton(): Locator = page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(ScreenText.LOG_IN))

    /** The login screen: its "Log in" button is shown. */
    fun assertLoginScreenShown() {
        loginButton().first().waitFor()
    }

    private fun logOut(): Locator = page.getByText(LOG_OUT_TEXT, Page.GetByTextOptions().setExact(true))

    private fun profile(): Locator = page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(PROFILE_TEXT))

    /**
     * Logged in (DES-002 D-5): the navigation bar's "Profile" entry is shown. The unchanged app offers "Log out" on every
     * signed-in screen and has the same "Profile" button; waits for it to appear.
     */
    fun assertLoggedIn() {
        profile().or(logOut()).first().waitFor()
    }

    /** Not logged in: no screen offers a navigation entry or "Log out". */
    fun assertNotLoggedIn() {
        assertTrue(logOut().count() == 0 && profile().count() == 0, "no signed-in screen is shown")
    }

    /** Signs out; with the navigation bar shown "Log out" is on Profile, so "Profile" is chosen first (D-5, Q-1). */
    fun signOut() {
        assertLoggedIn()
        if (page.getByLabel(NAVIGATION_BAR, Page.GetByLabelOptions().setExact(true)).count() > 0) press(PROFILE_TEXT)
        press(LOG_OUT_TEXT)
    }

    /** The browser window size in pixels (TC-6.1.1 uses 1280 × 800). */
    fun setWindowSize(width: Int, height: Int) = page.setViewportSize(width, height)

    /** The title of the browser tab (TC-9.2.1). */
    fun tabTitle(): String = page.title()

    fun screenshot(caseId: String, name: String) {
        page.screenshot(Page.ScreenshotOptions().setPath(Paths.get(evidenceFolder(caseId).resolve("$name.png").path)))
    }

    override fun close() {
        browser.close()
        playwright.close()
    }
}
