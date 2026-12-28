package io.github.tbgardner.fitness.acceptance.helper.server.standin

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** PLAN-007/TASK-2: every address of ARCH-007 §3.1's table in the new layout, and the root of today's. */
class SiteTest {
    private val root: File = Files.createTempDirectory("site-test").toFile().canonicalFile
    private val app = File(root, "app-build").apply { mkdirs() }
    private val pages = File(root, "web").apply { mkdirs() }

    init {
        File(app, "index.html").writeText("app")
        File(app, "app.js").writeText("js")
        File(app, "composeResources").mkdirs()
        File(app, "composeResources/font.ttf").writeText("font")
        File(pages, "about").mkdirs()
        File(pages, "about/about.html").writeText("home")
        File(pages, "privacy").mkdirs()
        File(pages, "privacy/privacy.html").writeText("privacy")
        File(pages, "sign-in").mkdirs()
        File(pages, "sign-in/sign-in-start.html").writeText("start")
    }

    private val home = Site(SiteLayout.HOME_PAGE, app, pages)
    private val today = Site(SiteLayout.ROOT_APP, app, pages)

    private fun Site.body(path: String, host: String = "fiare.app", query: String? = null): String? {
        val answer = answer(host, path, query) ?: return fallback()?.readText()
        return if (answer.status == 200) answer.file!!.readText() else null
    }

    @Test
    fun `new layout - the home page at the top`() {
        assertEquals("home", home.body("/"))
    }

    @Test
    fun `new layout - about with and without a slash is the same file`() {
        assertEquals("home", home.body("/about"))
        assertEquals("home", home.body("/about/"))
    }

    @Test
    fun `new layout - app without a slash is 301 to app with its query`() {
        assertEquals(SiteAnswer(301, location = "/app/?a=1&b=2"), home.answer("fiare.app", "/app", "a=1&b=2"))
        assertEquals(SiteAnswer(301, location = "/app/"), home.answer("fiare.app", "/app", null))
    }

    @Test
    fun `new layout - app with a slash is the web app, and its files are served`() {
        assertEquals("app", home.body("/app/"))
        assertEquals("js", home.body("/app/app.js"))
        assertEquals("font", home.body("/app/composeResources/font.ttf"))
    }

    @Test
    fun `new layout - an address inside the app other than the folder is not found`() {
        assertNull(home.body("/app/somewhere"))
        assertNull(home.body("/app.js"))
        assertNull(home.body("/app/../web/privacy/privacy.html"))
    }

    @Test
    fun `new layout - privacy and the sign-in start page as today`() {
        assertEquals("privacy", home.body("/privacy"))
        assertEquals("privacy", home.body("/privacy/"))
        assertEquals("start", home.body("/sign-in-start.html"))
    }

    @Test
    fun `new layout - www leads to the web host with path and query, then the rules`() {
        assertEquals(SiteAnswer(301, location = "https://fiare.app/app?x=1"), home.answer("www.fiare.app:47620", "/app", "x=1"))
        assertEquals(SiteAnswer(301, location = "https://fiare.app/"), home.answer("www.fiare.app", "/", null))
        assertEquals(SiteAnswer(301, location = "https://fiare.app/about"), home.answer("www.fiare.app", "/about", null))
    }

    @Test
    fun `www leads to the stand-in's own address with path and query when it is given one`() {
        for (layout in SiteLayout.entries) {
            val own = Site(layout, app, pages, wwwOrigin = "http://127.0.0.1:47620")
            assertEquals(SiteAnswer(301, location = "http://127.0.0.1:47620/app?x=1"), own.answer("www.fiare.app", "/app", "x=1"))
            assertEquals(SiteAnswer(301, location = "http://127.0.0.1:47620/"), own.answer("www.fiare.app:80", "/", null))
            assertEquals("privacy", own.body("/privacy", host = "127.0.0.1:47620"))
        }
    }

    @Test
    fun `www setting - off by default, own-origin turns it on and anything else stops`() {
        assertEquals(false, parseWwwRedirects(null))
        assertEquals(false, parseWwwRedirects(""))
        assertEquals(true, parseWwwRedirects("own-origin"))
        assertNull(parseWwwRedirects("true"))
    }

    @Test
    fun `today's layout - the root is the web app, and the pages stay`() {
        assertEquals("app", today.body("/"))
        assertEquals("js", today.body("/app.js"))
        assertEquals("privacy", today.body("/privacy"))
        assertEquals("home", today.body("/about"))
        assertEquals("start", today.body("/sign-in-start.html"))
        assertEquals("app", today.body("/anything-else"))
    }

    @Test
    fun `layout setting - home-page is the default and anything else stops`() {
        assertEquals(SiteLayout.HOME_PAGE, SiteLayout.parse(null))
        assertEquals(SiteLayout.HOME_PAGE, SiteLayout.parse(""))
        assertEquals(SiteLayout.ROOT_APP, SiteLayout.parse("root-app"))
        assertNull(SiteLayout.parse("nope"))
    }
}
