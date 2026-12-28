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
class ProdStandIn(val layout: Layout = Layout.configured) : AutoCloseable {
    /**
     * What `https://fiare.app/` serves (PLAN-007/TASK-5, ARCH-007 §3.1, D-7). [ROOT_APP] is today's layout, the web app at the root;
     * [HOME_PAGE] is the new one, the home page (web/about/about.html) at `/`, `/about` and `/about/`, `/app` answering 301 to `/app/`
     * with its query, and the web app's login screen at `/app/`. The shared stand-in takes the system property
     * acceptance.standinLayout (root-app or home-page); the task that moves the app changes its default and its cases.
     */
    enum class Layout {
        ROOT_APP,
        HOME_PAGE,
        ;

        companion object {
            val configured: Layout
                get() = when (val chosen = System.getProperty("acceptance.standinLayout").orEmpty().ifBlank { "root-app" }) {
                    "root-app" -> ROOT_APP
                    "home-page" -> HOME_PAGE
                    else -> error("acceptance.standinLayout must be root-app or home-page, not $chosen")
                }
        }
    }

    val hosts: List<String> = listOf("fiare.app", "www.fiare.app", "api.fiare.app")

    /** A loopback port nothing listens on: plain HTTP to the API host leads here, as the real API listens on 443 only (TC-7.1.2). */
    val closedPort: Int = java.net.ServerSocket(0, 1, InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))).use { it.localPort }

    private val workDir: File = Files.createTempDirectory("e2e-prod-standin").toFile()
    private val serverContext: SSLContext
    val clientSslContext: SSLContext

    private val executor = java.util.concurrent.Executors.newCachedThreadPool { r -> Thread(r).apply { isDaemon = true } }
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
        // One thread per connection: a browser opens idle connections next to the busy ones, and with the default single thread one
        // of them blocks every other request, so a page with several files never finishes loading (the home page, PLAN-007/TASK-21).
        http.executor = executor
        https.executor = executor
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
            layout == Layout.HOME_PAGE -> serveHomeLayout(exchange, path)
            path == "/" -> page(exchange, loginPage())
            path == "/privacy" -> page(exchange, privacyPage())
            else -> page(exchange, "Not found", status = 404, type = "text/plain; charset=utf-8")
        }
    }

    /** The addresses of ARCH-007 §3.1 on the bare host. */
    private fun serveHomeLayout(exchange: HttpExchange, path: String) {
        when (path) {
            "/", "/about", "/about/" -> page(exchange, repoFile("web/about/about.html"))
            "/app" -> redirect(exchange, 301, "https://fiare.app/app/" + (exchange.requestURI.rawQuery?.let { "?$it" } ?: ""))
            "/app/", "/app/index.html" -> page(exchange, loginPage())
            "/privacy", "/privacy/" -> page(exchange, privacyPage())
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
    private fun privacyPage(): String = repoFile("web/privacy/privacy.html")

    private fun repoFile(relative: String): String {
        val root = checkNotNull(System.getProperty("acceptance.repoRoot")) { "the system property acceptance.repoRoot is not set" }
        return File(root, relative).readText()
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
        executor.shutdownNow()
        workDir.deleteRecursively()
    }

    companion object {
        /** One stand-in per test JVM, started on first use and stopped when the JVM ends. */
        val shared: ProdStandIn by lazy { ProdStandIn().also { s -> Runtime.getRuntime().addShutdownHook(Thread { s.close() }) } }
    }
}
