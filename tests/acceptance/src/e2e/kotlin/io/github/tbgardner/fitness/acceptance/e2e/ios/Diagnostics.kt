@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.tbgardner.fitness.acceptance.e2e.ios

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.acceptance.IosAppConfiguration
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.engine.darwin.DarwinHttpRequestException
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSThread
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.writeToFile

/**
 * FLC-027: why does the app under the iOS e2e tests say "Cannot connect"? Before the first case this writes, to the test output and
 * to <evidence folder>/diagnostics/diagnostics.txt, (1) which configuration the app was built with, each value as "set" or
 * "missing" and the URLs as their host only, and (2) the outcome of one plain HTTPS request to the Cognito endpoint and one to
 * the API, with the same engine the app uses on iOS (Darwin), on and off the main thread. Never a code, a token or an email
 * (DES-001 §9). A failure here is never a case's failure.
 */
internal object Diagnostics {
    private var done = false

    fun runOnce() {
        if (done) return
        done = true
        val report = StringBuilder()

        fun line(text: String) {
            report.appendLine(text)
            println("FLC-027 diagnostics: $text")
        }
        try {
            line("configuration the app was built with (Gradle properties fitness.*):")
            for ((name, value) in IosAppConfiguration.values) line("  $name: $value")
            line("configuration of the tests (acceptance.*):")
            line("  userPoolId: ${state(DevStack.USER_POOL_ID)}, apiUrl host: ${host(DevStack.API_URL)}")
            line("  region: ${DevStack.REGION}")
            val targets =
                listOf(
                    "cognito" to "https://cognito-idp.${DevStack.REGION}.amazonaws.com/",
                    "api" to DevStack.API_URL,
                )
            for ((name, url) in targets) {
                if (url.isEmpty()) {
                    line("request to $name: no URL")
                    continue
                }
                val shown = host(url)
                line("request to $name ($shown), main thread: ${request(url, onMainThread = true)}")
                line("request to $name ($shown), off the main thread: ${request(url, onMainThread = false)}")
            }
        } catch (e: Throwable) {
            line("diagnostics failed: ${e::class.simpleName}: ${e.message}")
        }
        try {
            save(report.toString())
        } catch (e: Throwable) {
            println("FLC-027 diagnostics: not saved: ${e.message}")
        }
    }

    private fun state(value: String) = if (value.isEmpty()) "missing" else "set"

    private fun host(url: String): String =
        if (url.isEmpty()) "missing" else url.substringAfter("://").substringBefore('/').substringBefore(':')

    private fun request(url: String, onMainThread: Boolean): String {
        val client = HttpClient(Darwin)
        return try {
            runBlocking {
                withTimeout(20_000) {
                    val where = if (onMainThread) "main thread: ${NSThread.isMainThread}" else "background"
                    val response: HttpResponse =
                        if (onMainThread) client.get(url) else withContext(Dispatchers.Default) { client.get(url) }
                    "status ${response.status.value} ($where)"
                }
            }
        } catch (e: Throwable) {
            describe(e)
        } finally {
            client.close()
        }
    }

    /** The exception's class and message and, for the Darwin engine's, the NSError's domain and code; then its causes. */
    private fun describe(error: Throwable): String {
        val parts = mutableListOf<String>()
        var e: Throwable? = error
        var depth = 0
        while (e != null && depth < 5) {
            val origin = (e as? DarwinHttpRequestException)?.origin
            val ns = if (origin != null) " [NSError domain=${origin.domain} code=${origin.code}]" else ""
            parts += "${e::class.qualifiedName}: ${e.message?.take(300)}$ns"
            e = e.cause
            depth += 1
        }
        return "failed: " + parts.joinToString(" <- caused by ")
    }

    private fun save(text: String) {
        val root = platform.Foundation.NSProcessInfo.processInfo.environment["ACCEPTANCE_EVIDENCE_DIR"] as? String ?: "build/evidence"
        val folder = "$root/diagnostics"
        NSFileManager.defaultManager.createDirectoryAtPath(folder, withIntermediateDirectories = true, attributes = null, error = null)
        @Suppress("CAST_NEVER_SUCCEEDS")
        (text as NSString).writeToFile("$folder/diagnostics.txt", atomically = true, encoding = NSUTF8StringEncoding, error = null)
    }
}
