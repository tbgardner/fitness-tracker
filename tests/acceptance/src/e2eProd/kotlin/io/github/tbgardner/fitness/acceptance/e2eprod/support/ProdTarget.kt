package io.github.tbgardner.fitness.acceptance.e2eprod.support

import io.github.tbgardner.fitness.acceptance.e2eprod.standin.ProdStandIn
import java.net.InetAddress
import java.net.InetSocketAddress
import javax.net.ssl.SSLContext

/*
 * Where the e2e-prod level sends its requests (PLAN-003/TASK-5, TST-003 e2e-prod, ARCH-003 §11.2 "HTTPS and HTTP requests to prod").
 *
 * The level only reads: GET requests to the prod web and API addresses, and a headless browser that opens the login screen and
 * /privacy. It has no account, no secret, no sign-in and sends no data (CP-003/NFR-6). The addresses are always the prod ones;
 * the Gradle property acceptance.prodTarget chooses where they lead:
 *   standin  (default) the local stand-in (standin/ProdStandIn.kt), which fakes the redirects of the prod addresses with a test
 *            certificate. Nothing leaves the machine. Used on pull requests and before review.
 *   live     the real prod addresses, through DNS and the system's trust store. Only the deploy workflow's prod job sets it.
 */

/** The prod addresses the cases name (TST-003 test_data). */
object ProdAddresses {
    const val WEB_HOST = "fiare.app"
    const val WWW_HOST = "www.fiare.app"
    const val API_HOST = "api.fiare.app"
    const val WEB = "https://$WEB_HOST"
    const val WWW = "https://$WWW_HOST"
    const val WEB_HTTP = "http://$WEB_HOST"
    const val WWW_HTTP = "http://$WWW_HOST"
    const val PRIVACY = "$WEB/privacy"
    const val ABOUT = "$WEB/about"

    /** The web app's address in the new layout (ARCH-007 §3.1). */
    const val APP = "$WEB/app/"
    const val API = "https://$API_HOST"
}

/** How a request reaches an address: the socket address to connect to and the trust to check the certificate with. */
interface ProdTarget {
    val name: String

    /** The address to connect to for [host] and [port]. The host name stays the one asked for: it is what the certificate is checked for. */
    fun socketAddress(host: String, port: Int): InetSocketAddress

    /** The trust the TLS handshake uses; null is the system's trust store. */
    fun sslContext(): SSLContext?

    /** Extra Chromium flags so the browser reaches this target with the same addresses. */
    fun chromiumArgs(): List<String>

    companion object {
        /** The target of this run, from the system property acceptance.prodTarget (default standin). */
        val current: ProdTarget by lazy {
            when (val chosen = System.getProperty("acceptance.prodTarget").orEmpty().ifBlank { "standin" }) {
                "standin" -> StandInTarget(ProdStandIn.shared)
                "live" -> LiveTarget
                else -> error("acceptance.prodTarget must be standin or live, not $chosen")
            }
        }
    }
}

/** The real addresses. */
object LiveTarget : ProdTarget {
    override val name = "live"

    override fun socketAddress(host: String, port: Int) = InetSocketAddress(host, port)

    override fun sslContext(): SSLContext? = null

    override fun chromiumArgs(): List<String> = emptyList()
}

/** The stand-in: the prod host names lead to 127.0.0.1 and the stand-in's ports; its certificate is the only one trusted. */
class StandInTarget(private val standIn: ProdStandIn) : ProdTarget {
    override val name = "standin"

    override fun socketAddress(host: String, port: Int): InetSocketAddress {
        require(host in standIn.hosts) { "the stand-in fakes only ${standIn.hosts}, not $host: nothing is sent elsewhere" }
        val target = if (host == ProdAddresses.API_HOST && port == 80) {
            standIn.closedPort // the API has no plain-HTTP listener
        } else if (port == 443) {
            standIn.httpsPort
        } else if (port == 80) {
            standIn.httpPort
        } else {
            error("port $port is not faked")
        }
        // The host name rides along with the loopback address, so the TLS handshake sends it (SNI) and checks the certificate for it.
        return InetSocketAddress(InetAddress.getByAddress(host, byteArrayOf(127, 0, 0, 1)), target)
    }

    override fun sslContext(): SSLContext = standIn.clientSslContext

    override fun chromiumArgs(): List<String> = listOf(
        "--host-resolver-rules=" + standIn.hosts.joinToString(", ") { "MAP $it 127.0.0.1:${standIn.httpsPort}" },
        "--ignore-certificate-errors",
    )
}
