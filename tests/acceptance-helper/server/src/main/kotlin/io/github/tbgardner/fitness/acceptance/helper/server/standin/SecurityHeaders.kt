package io.github.tbgardner.fitness.acceptance.helper.server.standin

import java.io.File
import java.security.MessageDigest
import java.util.Base64

/**
 * The headers CloudFront sends with every file of the web address (PLAN-007/TASK-22, ARCH-007 D-8). The same policy as
 * `infra/lib/web-hosting/security-headers.ts`, which builds the real one: keep the two in step (the CDK test and [SecurityHeadersTest]
 * name the same directives).
 *
 * The hashes of the two inline scripts are computed from the pages' files at start-up, as the CDK does when it runs.
 * [connectOrigins] are the places besides the own address that a page may connect to: Cognito's address (the run script points the
 * browser's `cognito-idp.<region>.amazonaws.com` at the stand-in) and the sign-in address.
 */
class SecurityHeaders(inlineScriptFiles: List<File>, connectOrigins: List<String>) {
    val headers: Map<String, String>

    init {
        val hashes = inlineScriptFiles.flatMap { file ->
            val scripts = inlineScripts(file.readText())
            check(scripts.isNotEmpty()) { "${file.name} has no inline script to hash (ARCH-007 D-8)" }
            scripts.map(::scriptHash)
        }
        headers = linkedMapOf(
            "Content-Security-Policy" to contentSecurityPolicy(hashes, connectOrigins),
            "X-Content-Type-Options" to "nosniff",
            "Referrer-Policy" to "no-referrer",
            "Strict-Transport-Security" to "max-age=31536000; includeSubDomains",
        )
    }

    companion object {
        /** The pages of `web/` with an inline script, by file name; found in the sub-folders of [pagesDir]. */
        private val INLINE_SCRIPT_PAGES = listOf("about.html", "sign-in-start.html")

        /** Headers for the pages of [pagesDir] (the repository's `web/` folder); null when there are no pages (the Android run). */
        fun forPages(pagesDir: File?, connectOrigins: List<String>): SecurityHeaders? {
            pagesDir ?: return null
            val files = pagesDir.listFiles { f -> f.isDirectory }.orEmpty().flatMap { dir ->
                dir.listFiles { f -> f.isFile && f.name in INLINE_SCRIPT_PAGES }.orEmpty().toList()
            }.sortedBy { it.name }
            if (files.isEmpty()) return null
            return SecurityHeaders(files, connectOrigins)
        }

        private val SCRIPT = Regex("""<script(\s[^>]*)?>([\s\S]*?)</script>""", RegexOption.IGNORE_CASE)
        private val SRC = Regex("""\ssrc\s*=""", RegexOption.IGNORE_CASE)

        /** The text of every inline script (a `<script>` without `src`), as the browser hashes it. */
        internal fun inlineScripts(html: String): List<String> =
            SCRIPT.findAll(html).filter { !SRC.containsMatchIn(it.groupValues[1]) }.map { it.groupValues[2] }.toList()

        /** `'sha256-<base64 of the SHA-256 of the text>'`. */
        internal fun scriptHash(content: String): String =
            "'sha256-" + Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(content.toByteArray())) + "'"

        internal fun contentSecurityPolicy(scriptHashes: List<String>, connectOrigins: List<String>): String = listOf(
            "default-src 'self'",
            "script-src 'self' 'wasm-unsafe-eval' ${scriptHashes.joinToString(" ")}".trim(),
            "style-src 'self' 'unsafe-inline'",
            "img-src 'self' data: blob:",
            "font-src 'self' data: blob:",
            "connect-src ${(listOf("'self'") + connectOrigins).joinToString(" ")}",
            "frame-src 'none'",
            "frame-ancestors 'none'",
            "object-src 'none'",
            "base-uri 'self'",
            "form-action 'self'",
        ).joinToString("; ")
    }
}
