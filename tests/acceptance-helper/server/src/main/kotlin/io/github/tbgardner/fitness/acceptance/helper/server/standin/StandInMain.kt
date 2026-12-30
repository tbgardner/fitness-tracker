package io.github.tbgardner.fitness.acceptance.helper.server.standin

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import io.github.tbgardner.fitness.acceptance.helper.HelperProtocol
import io.github.tbgardner.fitness.acceptance.helper.server.HelperService
import io.github.tbgardner.fitness.acceptance.helper.server.loopbackServerSocket
import io.github.tbgardner.fitness.acceptance.helper.server.serve
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.nio.file.Files
import java.security.KeyStore
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.ThreadLocalRandom
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/** The user pool's id as the web build is given it (`-Pfitness.userPoolId`); the part after `_` is the pool name SRP hashes. */
const val STANDIN_POOL_NAME = "StandIn"

/** Defaults the run script and the web build share: the web app and the API (http), and the Cognito stand-in (https). */
const val DEFAULT_WEB_PORT = 47620
const val DEFAULT_COGNITO_PORT = 47621

/** The port `www.fiare.app` leads to in a browser run (http and https), open only with STANDIN_WWW_REDIRECTS=own-origin. */
const val DEFAULT_WWW_PORT = 47622

/** The address the app calls Cognito at (shared/.../auth/CognitoApi.kt), for the region the run scripts build it with. */
private const val COGNITO_HOST = "cognito-idp.eu-central-1.amazonaws.com"
private const val PEM_LINE = 64

private val LOOPBACK: InetAddress = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))

/**
 * The local stand-in for the browser e2e level (PLAN-001/TASK-61, README.md). One process, on the loopback address only:
 * - the web app's local build, from STANDIN_WEB_DIR, the pages of `web/` from STANDIN_PAGES_DIR and the layout from STANDIN_LAYOUT
 *   (home-page, the app in /app/, the default; or root-app, the earlier one: Site.kt, ARCH-007 §3.1), and the API (DES-001.openapi.yaml) on STANDIN_WEB_PORT. Without
 *   STANDIN_WEB_DIR there is no web app: its addresses answer 404 (the Android run needs none);
 * - the Cognito JSON API over https on STANDIN_COGNITO_PORT, with a throwaway self-signed certificate made at start-up (the run
 *   script points the browser's `cognito-idp.<region>.amazonaws.com` here and lets it accept that certificate), and the API and the
 *   pages of `web/` again: the Android app talks https only, and opens the privacy notice at the same address.
 *   STANDIN_CERTIFICATE_FILE names a file that gets the certificate (PEM, never its key), for the emulator to trust;
 * - with STANDIN_WWW_REDIRECTS=own-origin (FLC-151), `www.fiare.app` over http and https on STANDIN_WWW_PORT, answering 301 to the web
 *   app's address above (WwwPort.kt);
 * - the acceptance helper's protocol on HELPER_PORT, backed by the same in-memory state, so codes and account status are the ones
 *   the stand-in made.
 * It holds no real credentials and calls no AWS service. Prints `standin ready` when every listener is up, and never an email,
 * a code or a token.
 */
fun main() {
    val webDir = System.getenv("STANDIN_WEB_DIR")?.takeIf { it.isNotBlank() }?.let(::File)
    if (webDir != null && !File(webDir, "index.html").isFile) {
        System.err.println("STANDIN_WEB_DIR must be the web app's build folder (with index.html), or unset")
        exitProcess(2)
    }
    val pagesDir = System.getenv("STANDIN_PAGES_DIR")?.takeIf { it.isNotBlank() }?.let(::File)
    val layout = SiteLayout.parse(System.getenv("STANDIN_LAYOUT")) ?: run {
        System.err.println("STANDIN_LAYOUT must be home-page (default) or root-app, or unset")
        exitProcess(2)
    }
    val wwwRedirects = parseWwwRedirects(System.getenv("STANDIN_WWW_REDIRECTS")) ?: run {
        System.err.println("STANDIN_WWW_REDIRECTS must be own-origin, or unset")
        exitProcess(2)
    }
    val webPort = System.getenv("STANDIN_WEB_PORT")?.toIntOrNull() ?: DEFAULT_WEB_PORT
    val site = Site(layout, webDir, pagesDir, wwwOrigin = if (wwwRedirects) "http://127.0.0.1:$webPort" else null)
    val cognitoPort = System.getenv("STANDIN_COGNITO_PORT")?.toIntOrNull() ?: DEFAULT_COGNITO_PORT
    val wwwPort = System.getenv("STANDIN_WWW_PORT")?.toIntOrNull() ?: DEFAULT_WWW_PORT
    val helperPort = System.getenv("HELPER_PORT")?.toIntOrNull() ?: HelperProtocol.DEFAULT_PORT

    val delay = parseDelay(System.getenv("STANDIN_DELAY_MS")) ?: run {
        System.err.println("STANDIN_DELAY_MS must be a number of milliseconds (\"250\") or a range (\"200-300\"), or unset")
        exitProcess(2)
    }
    answerDelay = delay

    val state = StandInState()
    val tokens = TokenIssuer()
    val api = InMemoryApi(state)
    val gateway = ApiGateway(api.router, tokens)
    val cognito = FakeCognito(state, tokens, STANDIN_POOL_NAME)
    val providers = ProviderStandIn(state, tokens)
    val helper =
        HelperService(
            state,
            state,
            StandInWorkoutLogger(state, gateway, tokens),
            { email -> state.user(email)?.let { api.resetData(it.userId) } ?: 0 },
            { email, password -> cognito.prepareFixedAccount(email, password, HelperProtocol.FIXED_ACCOUNT_PRIVACY_VERSION) },
            { state.signUps },
            { providers.accessCode },
            api::resetProviderNotice,
            StandInRestSettingsSetter(state, gateway, tokens),
        )

    val executor = Executors.newVirtualThreadPerTaskExecutor()
    // ARCH-007 D-8: the headers CloudFront sends with every file; Cognito is reached at its own name, the sign-in address is the Cognito port.
    val securityHeaders = SecurityHeaders.forPages(
        pagesDir,
        listOf("https://$COGNITO_HOST", "https://127.0.0.1:$cognitoPort", "https://localhost:$cognitoPort"),
    )?.headers.orEmpty()
    val web = HttpServer.create(InetSocketAddress(LOOPBACK, webPort), 0).apply {
        createContext("/") { exchange -> exchange.guarded { serveWeb(it, site, gateway, securityHeaders) } }
        setExecutor(executor)
        start()
    }
    val tls = selfSignedContext()
    val pages = Site(layout, null, pagesDir)
    val cognitoServer = HttpsServer.create(InetSocketAddress(LOOPBACK, cognitoPort), 0).apply {
        httpsConfigurator = HttpsConfigurator(tls)
        createContext("/") { exchange -> exchange.guarded { serveHttps(it, cognito, providers, gateway, pages) } }
        setExecutor(executor)
        start()
    }
    val www = if (wwwRedirects) WwwPort(site, tls, InetSocketAddress(LOOPBACK, wwwPort)).apply { start() } else null
    thread(isDaemon = true, name = "helper") { serve(helper, loopbackServerSocket(helperPort)) }
    Runtime.getRuntime().addShutdownHook(
        Thread {
            web.stop(0)
            cognitoServer.stop(0)
            www?.close()
        },
    )
    println(if (delay.last > 0) "standin delay: ${delay.first}-${delay.last} ms per Cognito and API answer" else "standin delay: none")
    val wwwPart = www?.let { " www 127.0.0.1:${it.port}" }.orEmpty()
    println("standin ready: web http://127.0.0.1:$webPort cognito https://127.0.0.1:$cognitoPort helper 127.0.0.1:$helperPort$wwwPart")
    System.out.flush()
    Thread.currentThread().join()
}

/** Milliseconds to hold back each Cognito and API answer (STANDIN_DELAY_MS); 0..0 is no delay. */
private var answerDelay: IntRange = 0..0

/**
 * STANDIN_DELAY_MS: "250" or a range "200-300" (a random time in it for each answer). Unset, empty or 0 is no delay.
 * Returns null for any other value.
 */
internal fun parseDelay(value: String?): IntRange? {
    val text = value?.trim().orEmpty()
    if (text.isEmpty()) return 0..0
    val match = Regex("""(\d{1,6})(?:-(\d{1,6}))?""").matchEntire(text) ?: return null
    val low = match.groupValues[1].toInt()
    val high = match.groupValues[2].ifEmpty { match.groupValues[1] }.toInt()
    return if (low <= high) low..high else null
}

/** Holds the calling request back for the chosen time (each request has its own virtual thread, so nothing else waits). */
private fun holdBack() {
    val range = answerDelay
    if (range.last <= 0) return
    Thread.sleep(ThreadLocalRandom.current().nextLong(range.first.toLong(), range.last.toLong() + 1))
}

/** STANDIN_LOG_REQUESTS=1: one line per call (the action or method and path, and the status or error name), to see what a failing case did. Nothing of a body. */
private fun logRequest(line: String) {
    if (System.getenv("STANDIN_LOG_REQUESTS") == "1") System.err.println(line)
}

/** A failure answers 500 with the error's class only: never the message, which could hold an email or a code. */
private fun HttpExchange.guarded(block: (HttpExchange) -> Unit) {
    use {
        try {
            block(it)
        } catch (e: Exception) {
            System.err.println("standin: request failed (${e::class.simpleName})")
            runCatching { reply(500, "text/plain", "failed".toByteArray()) }
        }
    }
}

private fun HttpExchange.reply(status: Int, type: String, body: ByteArray, extra: Map<String, String> = emptyMap()) {
    responseHeaders.add("Content-Type", type)
    extra.forEach { (k, v) -> responseHeaders.add(k, v) }
    if (body.isEmpty()) sendResponseHeaders(status, -1) else sendResponseHeaders(status, body.size.toLong())
    if (body.isNotEmpty()) responseBody.use { it.write(body) }
}

private fun serveHttps(exchange: HttpExchange, cognito: FakeCognito, providers: ProviderStandIn, gateway: ApiGateway, pages: Site) {
    // PLAN-004/TASK-9: Cognito's hosted sign-in address and the stand-in provider's page share this port.
    val path = exchange.requestURI.path
    if (providers.handles(path)) {
        val headers = exchange.requestHeaders.entries.associate { it.key.lowercase() to it.value.first() }
        val body = exchange.requestBody.readBytes().decodeToString()
        val answer = providers.handle(
            exchange.requestMethod,
            path,
            exchange.requestHeaders.getFirst("Host").orEmpty(),
            headers,
            exchange.requestURI.rawQuery.orEmpty(),
            body,
        )
        logRequest("provider ${exchange.requestMethod} $path ${answer.status}")
        return exchange.reply(answer.status, answer.headers["content-type"] ?: "text/plain", answer.body, answer.headers - "content-type")
    }
    // Only a Cognito call names its action in this header; the web app's preflight has it in a list of header names.
    val target = exchange.requestHeaders.getFirst("X-Amz-Target")
    if (target == null && exchange.requestMethod != "OPTIONS") return serveWeb(exchange, pages, gateway)
    // The app runs on another origin (the web server's port): allow it, and answer its preflight.
    val cors = mapOf(
        "Access-Control-Allow-Origin" to "*",
        "Access-Control-Allow-Headers" to "*",
        "Access-Control-Allow-Methods" to "POST, OPTIONS",
    )
    if (exchange.requestMethod == "OPTIONS") return exchange.reply(204, "text/plain", ByteArray(0), cors)
    val action = target.orEmpty().removePrefix("AWSCognitoIdentityProviderService.")
    val body = exchange.requestBody.readBytes().decodeToString()
    // Before the call, so the helper has a new code only when the app is about to get its answer.
    holdBack()
    try {
        val answer = cognito.call(action, FakeCognito.parse(body))
        logRequest("cognito $action 200")
        exchange.reply(200, "application/x-amz-json-1.1", answer.toString().toByteArray(), cors)
    } catch (e: CognitoError) {
        logRequest("cognito $action ${e.type}")
        exchange.reply(400, "application/x-amz-json-1.1", FakeCognito.errorBody(e).toByteArray(), cors)
    }
}

/** The API, and the web app's pages when there is a [webDir]. */
private fun serveWeb(exchange: HttpExchange, site: Site, gateway: ApiGateway, securityHeaders: Map<String, String> = emptyMap()) {
    val method = exchange.requestMethod
    val path = exchange.requestURI.path
    // A navigation is the browser opening a page; every other request is the app calling the API.
    if (exchange.requestHeaders.getFirst("Sec-Fetch-Mode") != "navigate") {
        val query = exchange.requestURI.rawQuery.orEmpty().split('&').filter { it.isNotEmpty() }.associate {
            URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8")
        }
        val body = exchange.requestBody.readBytes().decodeToString()
        val response = gateway.handle(method, path, query, exchange.requestHeaders.getFirst("Authorization"), body)
        if (response != null) {
            holdBack()
            logRequest("api $method $path ${response.status}")
            return exchange.reply(response.status, "application/json", response.body.toByteArray())
        }
    }
    if (method != "GET" && method != "HEAD") return exchange.reply(404, "text/plain", "not found".toByteArray())
    val host = exchange.requestHeaders.getFirst("Host").orEmpty()
    // null: today's layout's fallback for an address nothing answers, the web app's index.html (when there is a web app).
    val answer = site.answer(host, path, exchange.requestURI.rawQuery)
    if (answer?.location != null) {
        return exchange.reply(answer.status, "text/plain", ByteArray(0), mapOf("Location" to answer.location) + securityHeaders)
    }
    val target = answer?.file ?: (if (answer == null) site.fallback() else null)
        ?: return exchange.reply(404, "text/plain", "not found".toByteArray(), securityHeaders)
    exchange.reply(200, contentType(target.name), Files.readAllBytes(target.toPath()), securityHeaders)
}

private fun contentType(name: String): String = when (name.substringAfterLast('.', "")) {
    "html" -> "text/html; charset=utf-8"
    "js", "mjs" -> "text/javascript; charset=utf-8"
    "wasm" -> "application/wasm"
    "css" -> "text/css; charset=utf-8"
    "json" -> "application/json"
    "ttf" -> "font/ttf"
    "png" -> "image/png"
    "svg" -> "image/svg+xml"
    "xml" -> "application/xml"
    else -> "application/octet-stream"
}

/**
 * A TLS context with a self-signed certificate made now with the JDK's keytool, for the throwaway key of this run only. It names the
 * Cognito host and 127.0.0.1, so a client that trusts it (the Android emulator) can check the host name. Valid from yesterday, for an
 * emulator whose clock is behind.
 */
internal fun selfSignedContext(): SSLContext {
    val dir = Files.createTempDirectory("standin-tls")
    val store = dir.resolve("standin.p12").toFile()
    val password = "standin".toCharArray()
    val keytool = File(System.getProperty("java.home"), "bin/keytool").path
    val process = ProcessBuilder(
        keytool, "-genkeypair", "-alias", "standin", "-keyalg", "RSA", "-keysize", "2048", "-startdate", "-1d", "-validity", "3",
        "-dname", "CN=cognito-idp.stand-in", "-ext", "san=dns:$COGNITO_HOST,dns:localhost,ip:127.0.0.1", "-ext", "bc:c=ca:true",
        "-storetype", "PKCS12",
        "-keystore", store.path, "-storepass", String(password),
    ).redirectErrorStream(true).start()
    check(process.waitFor() == 0) { "keytool failed" }
    val keys = KeyStore.getInstance("PKCS12").apply { store.inputStream().use { load(it, password) } }
    store.delete()
    dir.toFile().delete()
    System.getenv("STANDIN_CERTIFICATE_FILE")?.takeIf { it.isNotBlank() }?.let { file ->
        val certificate = Base64.getMimeEncoder(PEM_LINE, "\n".toByteArray()).encodeToString(keys.getCertificate("standin").encoded)
        File(file).writeText("-----BEGIN CERTIFICATE-----\n$certificate\n-----END CERTIFICATE-----\n")
    }
    val factory = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(keys, password) }
    return SSLContext.getInstance("TLS").apply { init(factory.keyManagers, null, null) }
}
