package io.github.tbgardner.fitness.acceptance.e2eprod.standin

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.file.Files
import java.security.KeyStore
import java.util.UUID
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory

/**
 * The local stand-in of the e2e-prod level (PLAN-003/TASK-5): it fakes the redirects of the prod addresses so the level's cases can
 * run before a review and on every pull request, with no network and no AWS account (ARCH-003 §3.1, TST-003 e2e-prod):
 *
 * - `http://fiare.app/…` and `http://www.fiare.app/…` answer 301 to `https://fiare.app/…` and send no body.
 * - `https://www.fiare.app/…` answers 301 to `https://fiare.app/…`, path and query kept.
 * - `https://fiare.app/` serves a page with the login screen's "Log in" button; `https://fiare.app/privacy` serves the repository's
 *   privacy page (web/privacy/privacy.html), also with a query.
 * - Everything else on the bare address answers 404.
 *
 * It listens on 127.0.0.1 only, on free ports, and presents a certificate made at start-up (keytool, valid for the three prod host
 * names), which only [clientSslContext] and the browser's flags trust. It stands in for what the prod deployment will do; it is
 * not the proof: the post-deployment run against the real addresses is.
 */
class ProdStandIn private constructor() : AutoCloseable {
    val hosts: List<String> = listOf("fiare.app", "www.fiare.app", "api.fiare.app")

    /** A loopback port nothing listens on: plain HTTP to the API host leads here, as the real API listens on 443 only (TC-7.1.2). */
    val closedPort: Int = java.net.ServerSocket(0, 1, InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))).use { it.localPort }

    private val workDir: File = Files.createTempDirectory("e2e-prod-standin").toFile()
    private val serverContext: SSLContext
    val clientSslContext: SSLContext

    private val http: HttpServer
    private val https: HttpsServer

    val httpPort: Int get() = http.address.port
    val httpsPort: Int get() = https.address.port

    init {
        val keyStoreFile = File(workDir, "standin.p12")
        val password = UUID.randomUUID().toString().toCharArray()
        makeCertificate(keyStoreFile, password)
        val keyStore = KeyStore.getInstance("PKCS12").apply { keyStoreFile.inputStream().use { load(it, password) } }

        serverContext =
            SSLContext.getInstance("TLS").apply {
                val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(keyStore, password) }
                init(keys.keyManagers, null, null)
            }
        val trusted = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null, null) }
        trusted.setCertificateEntry("standin", keyStore.getCertificate("standin"))
        clientSslContext =
            SSLContext.getInstance("TLS").apply {
                val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(trusted) }
                init(null, trust.trustManagers, null)
            }

        val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
        http = HttpServer.create(InetSocketAddress(loopback, 0), 0)
        http.createContext("/") { exchange -> exchange.use { redirectToHttps(it) } }
        https = HttpsServer.create(InetSocketAddress(loopback, 0), 0)
        https.httpsConfigurator = HttpsConfigurator(serverContext)
        https.createContext("/") { exchange -> exchange.use { serveHttps(it) } }
        http.start()
        https.start()
    }

    /** Like CloudFront's redirect-to-HTTPS (ARCH-003 D-3): a 301 with a short generated HTML body, never the web app. */
    private fun redirectToHttps(exchange: HttpExchange) {
        val bytes =
            (
                "<html><head><title>301 Moved Permanently</title></head>" +
                    "<body><h1>301 Moved Permanently</h1><hr>CloudFront</body></html>"
                ).toByteArray()
        exchange.responseHeaders.add("Location", "https://fiare.app" + pathAndQuery(exchange))
        exchange.responseHeaders.add("Content-Type", "text/html")
        if (exchange.requestMethod == "HEAD") {
            exchange.sendResponseHeaders(301, -1)
        } else {
            exchange.sendResponseHeaders(301, bytes.size.toLong())
            exchange.responseBody.write(bytes)
        }
    }

    private fun serveHttps(exchange: HttpExchange) {
        val host = exchange.requestHeaders.getFirst("Host").orEmpty().substringBefore(':')
        val path = exchange.requestURI.path
        when {
            host == "www.fiare.app" -> redirect(exchange, 301, "https://fiare.app" + pathAndQuery(exchange))
            path == "/" -> page(exchange, loginPage())
            path == "/privacy" -> page(exchange, privacyPage())
            else -> page(exchange, "Not found", status = 404, type = "text/plain; charset=utf-8")
        }
    }

    private fun pathAndQuery(exchange: HttpExchange): String =
        exchange.requestURI.rawPath + (exchange.requestURI.rawQuery?.let { "?$it" } ?: "")

    private fun redirect(exchange: HttpExchange, status: Int, location: String) {
        exchange.responseHeaders.add("Location", location)
        exchange.sendResponseHeaders(status, -1) // no body
    }

    private fun page(exchange: HttpExchange, html: String, status: Int = 200, type: String = "text/html; charset=utf-8") {
        val bytes = html.toByteArray()
        exchange.responseHeaders.add("Content-Type", type)
        if (exchange.requestMethod == "HEAD") {
            exchange.sendResponseHeaders(status, -1)
        } else {
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.write(bytes)
        }
    }

    private fun loginPage(): String =
        checkNotNull(ProdStandIn::class.java.getResourceAsStream("/standin/login.html")) { "standin/login.html is missing" }
            .use { String(it.readAllBytes()) }

    /** The page the repository serves at /privacy (web/privacy/privacy.html): the property acceptance.repoRoot names the checkout. */
    private fun privacyPage(): String {
        val root = checkNotNull(System.getProperty("acceptance.repoRoot")) { "the system property acceptance.repoRoot is not set" }
        return File(root, "web/privacy/privacy.html").readText()
    }

    private fun makeCertificate(keyStoreFile: File, password: CharArray) {
        val keytool = File(System.getProperty("java.home"), "bin/keytool").absolutePath
        val process =
            ProcessBuilder(
                keytool, "-genkeypair", "-alias", "standin", "-keyalg", "RSA", "-keysize", "2048", "-validity", "2",
                "-dname", "CN=fiare.app", "-ext", "san=dns:fiare.app,dns:www.fiare.app,dns:api.fiare.app",
                "-storetype", "PKCS12", "-keystore", keyStoreFile.absolutePath, "-storepass:env", "STANDIN_STORE_PASSWORD",
            ).redirectErrorStream(true).apply { environment()["STANDIN_STORE_PASSWORD"] = String(password) }.start()
        val output = process.inputStream.bufferedReader().readText()
        check(process.waitFor() == 0) { "keytool could not make the stand-in's certificate: $output" }
    }

    override fun close() {
        http.stop(0)
        https.stop(0)
        workDir.deleteRecursively()
    }

    companion object {
        /** One stand-in per test JVM, started on first use and stopped when the JVM ends. */
        val shared: ProdStandIn by lazy { ProdStandIn().also { s -> Runtime.getRuntime().addShutdownHook(Thread { s.close() }) } }
    }
}
