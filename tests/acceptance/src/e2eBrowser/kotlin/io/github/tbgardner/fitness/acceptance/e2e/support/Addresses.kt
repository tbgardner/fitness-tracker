package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Page
import com.microsoft.playwright.TimeoutError
import io.github.tbgardner.fitness.acceptance.DevStack
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.Collections

/*
 * Helpers for the custom-domain e2e cases (PLAN-003/TASK-4, ARCH-003 D-4, §13): the address of the page, the browser's network
 * log and plain HTTP requests. The API address is DevStack.API_URL, the stack output the run was made with, never a guess from
 * a host name: it is whatever address the deployed stack has.
 */

/** One request the page made: its method, address and, once it is answered, the status. */
data class LoggedRequest(val method: String, val url: String, val status: Int?) {
    /** True when the request went to the API address of the dev stack (DevStack.API_URL). */
    fun isApiRequest(): Boolean = DevStack.API_URL.isNotEmpty() && url.startsWith(DevStack.API_URL.trimEnd('/') + "/")

    /** The host of the address. */
    val host: String get() = URI(url).host.orEmpty()
}

/** The requests a page makes, from the moment it is attached (the browser's network log). Safe to read while the page runs. */
class RequestLog(page: Page) {
    private val entries = Collections.synchronizedList(mutableListOf<LoggedRequest>())

    init {
        page.onRequest { request -> entries += LoggedRequest(request.method(), request.url(), null) }
        page.onResponse { response ->
            val url = response.url()
            val method = response.request().method()
            synchronized(entries) {
                val i = entries.indexOfLast { it.status == null && it.url == url && it.method == method }
                if (i >= 0) entries[i] = entries[i].copy(status = response.status())
            }
        }
    }

    /** A copy of the requests so far, oldest first. */
    fun all(): List<LoggedRequest> = synchronized(entries) { entries.toList() }

    /** The requests so far that went to the API address of the dev stack. */
    fun apiRequests(): List<LoggedRequest> = all().filter { it.isApiRequest() }
}

/** The address the page shows now (the browser's address bar). */
fun Visitor.pageAddress(): String = page.url()

/** The browser's network log of this visitor's page, from its first load. */
fun Visitor.requestLog(): RequestLog = log

/**
 * The page's API requests, read once each has its answer or after 10 s: a request made just before is still open when the screen is
 * already shown. One that never gets an answer keeps the status null, for the test to fail on. Waits through the page, because
 * Playwright hands out the answers only while one of its calls runs.
 */
fun Visitor.answeredApiRequests(): List<LoggedRequest> {
    try {
        page.waitForCondition(
            { log.apiRequests().let { requests -> requests.isNotEmpty() && requests.all { it.status != null } } },
            Page.WaitForConditionOptions().setTimeout(10_000.0),
        )
    } catch (_: TimeoutError) {
        // The caller's assertion tells what is missing.
    }
    return log.apiRequests()
}

/** What a plain HTTP request got: no redirect is followed, so a redirect's status and `Location` can be read. */
data class PlainResponse(val status: Int, val location: String?, val body: String)

private val plainClient: HttpClient = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build()

/** A request with no browser (TC-6.1.2, TC-7.2.2): [method] to [url], without following a redirect. Sends no account data. */
fun plainRequest(url: String, method: String = "GET"): PlainResponse {
    val request = HttpRequest.newBuilder(URI(url)).method(method, HttpRequest.BodyPublishers.noBody()).build()
    val response = plainClient.send(request, HttpResponse.BodyHandlers.ofString())
    return PlainResponse(response.statusCode(), response.headers().firstValue("location").orElse(null), response.body())
}
