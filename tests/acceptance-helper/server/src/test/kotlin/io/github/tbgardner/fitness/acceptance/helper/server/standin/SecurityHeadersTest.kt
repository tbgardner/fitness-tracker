package io.github.tbgardner.fitness.acceptance.helper.server.standin

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** PLAN-007/TASK-22: the stand-in sends the headers of ARCH-007 D-8. */
class SecurityHeadersTest {
    private val pages: File = Files.createTempDirectory("headers-test").toFile().canonicalFile

    private fun page(dir: String, name: String, script: String) {
        File(pages, dir).mkdirs()
        File(pages, "$dir/$name").writeText("<html><script src=\"app.js\"></script><script>$script</script></html>")
    }

    private fun directives(csp: String) = csp.split(";").associate { part ->
        val words = part.trim().split(Regex("\\s+"))
        words.first() to words.drop(1)
    }

    @Test
    fun `the four headers, with the policy's parts`() {
        page("about", "about.html", "var a = 1;")
        page("sign-in", "sign-in-start.html", "var b = 2;")
        val headers = SecurityHeaders.forPages(
            pages,
            listOf("https://cognito-idp.eu-central-1.amazonaws.com", "https://127.0.0.1:47621"),
        )!!.headers
        assertEquals("nosniff", headers["X-Content-Type-Options"])
        assertEquals("no-referrer", headers["Referrer-Policy"])
        assertEquals("max-age=31536000; includeSubDomains", headers["Strict-Transport-Security"])
        val csp = directives(headers.getValue("Content-Security-Policy"))
        assertEquals(
            listOf("'self'", "'wasm-unsafe-eval'", SecurityHeaders.scriptHash("var a = 1;"), SecurityHeaders.scriptHash("var b = 2;")),
            csp["script-src"],
        )
        assertEquals(listOf("'self'", "https://cognito-idp.eu-central-1.amazonaws.com", "https://127.0.0.1:47621"), csp["connect-src"])
        assertEquals(listOf("'self'", "data:", "blob:"), csp["img-src"])
        assertEquals(listOf("'self'", "data:", "blob:"), csp["font-src"])
        assertEquals(listOf("'self'", "'unsafe-inline'"), csp["style-src"])
        for (name in listOf("frame-src", "frame-ancestors", "object-src")) assertEquals(listOf("'none'"), csp[name], name)
        assertEquals(listOf("'self'"), csp["form-action"])
        assertEquals(listOf("'self'"), csp["default-src"])
        assertEquals(listOf("'self'"), csp["base-uri"])
        assertEquals(
            setOf(
                "default-src", "script-src", "style-src", "img-src", "font-src", "connect-src",
                "frame-src", "frame-ancestors", "object-src", "base-uri", "form-action",
            ),
            csp.keys,
        )
    }

    @Test
    fun `a changed inline script changes its hash`() {
        page("about", "about.html", "var a = 1;")
        page("sign-in", "sign-in-start.html", "var b = 2;")
        val before = SecurityHeaders.forPages(pages, emptyList())!!.headers.getValue("Content-Security-Policy")
        page("about", "about.html", "var a = 3;")
        val after = SecurityHeaders.forPages(pages, emptyList())!!.headers.getValue("Content-Security-Policy")
        assertNotEquals(before, after)
        assertTrue(after.contains(SecurityHeaders.scriptHash("var a = 3;")))
    }

    @Test
    fun `no pages, no headers`() {
        assertNull(SecurityHeaders.forPages(null, emptyList()))
        assertNull(SecurityHeaders.forPages(pages, emptyList()))
    }
}
