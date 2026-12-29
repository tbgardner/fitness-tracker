package io.github.tbgardner.fitness.acceptance.helper.server.standin

import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

/** FLC-151: the one port of `www.fiare.app` answers http and https with the redirect to the stand-in's own address. */
class WwwPortTest {
    private val loopback = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
    private val site = Site(SiteLayout.HOME_PAGE, null, null, wwwOrigin = "http://127.0.0.1:47620")
    private val www = WwwPort(site, selfSignedContext(), InetSocketAddress(loopback, 0)).apply { start() }

    @AfterTest
    fun close() = www.close()

    private fun plain() = Socket(loopback, www.port)

    /** A client that takes the throwaway certificate, as the browser of a local run does. */
    private fun secure(): Socket {
        val anyCertificate = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(anyCertificate), SecureRandom()) }
        return context.socketFactory.createSocket(loopback, www.port)
    }

    private fun Socket.get(target: String, host: String): List<String> = use {
        it.soTimeout = 10_000
        it.getOutputStream().apply {
            write("GET $target HTTP/1.1\r\nHost: $host\r\nAccept: */*\r\n\r\n".toByteArray())
            flush()
        }
        it.getInputStream().readBytes().decodeToString().split("\r\n")
    }

    @Test
    fun `plain http and TLS on the same port get the redirect with path and query`() {
        for (connect in listOf(::plain, ::secure)) {
            val answer = connect().get("/app?a=1&b=%20", "www.fiare.app")
            assertEquals("HTTP/1.1 301 Moved Permanently", answer.first())
            assertContains(answer, "Location: http://127.0.0.1:47620/app?a=1&b=%20")
            assertContains(connect().get("/", "www.fiare.app"), "Location: http://127.0.0.1:47620/")
        }
    }

    @Test
    fun `a host without www is not found`() {
        assertEquals("HTTP/1.1 404 Not Found", plain().get("/", "fiare.app").first())
    }

    @Test
    fun `a connection closed without a request does not stop the port`() {
        plain().close()
        assertEquals("HTTP/1.1 301 Moved Permanently", plain().get("/", "www.fiare.app").first())
    }
}
