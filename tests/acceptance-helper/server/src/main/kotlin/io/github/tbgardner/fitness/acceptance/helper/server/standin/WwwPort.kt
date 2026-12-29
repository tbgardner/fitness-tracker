package io.github.tbgardner.fitness.acceptance.helper.server.standin

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.io.SequenceInputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URI
import javax.net.ssl.SSLContext
import kotlin.concurrent.thread

/**
 * The port `www.fiare.app` leads to in a local browser run (FLC-151). It takes TLS and plain HTTP on one port, because Chromium's
 * `--host-resolver-rules` sends a host to one port whatever the scheme: a connection whose first byte is 0x16 starts a TLS handshake.
 * Either way it answers one request with the redirect [site] gives for its host and closes; anything else is a 404. It serves no page.
 */
internal class WwwPort(private val site: Site, private val tls: SSLContext, address: InetSocketAddress) : AutoCloseable {
    private val server = ServerSocket().apply { bind(address) }

    val port: Int get() = server.localPort

    fun start() {
        thread(isDaemon = true, name = "www") {
            while (!server.isClosed) {
                val socket = try {
                    server.accept()
                } catch (_: SocketException) {
                    continue // closed: the loop ends
                }
                Thread.startVirtualThread { serve(socket) }
            }
        }
    }

    override fun close() = server.close()

    private fun serve(socket: Socket) {
        try {
            socket.use {
                it.soTimeout = READ_TIMEOUT_MS
                val first = it.getInputStream().read()
                if (first == -1) return // a connection the browser opened ahead and did not use
                val consumed = ByteArrayInputStream(byteArrayOf(first.toByte()))
                if (first == TLS_HANDSHAKE) {
                    // A server-side TLS socket over the open connection, given the byte already read.
                    tls.socketFactory.createSocket(it, consumed, true).use { secure -> answer(secure, secure.getInputStream()) }
                } else {
                    answer(it, SequenceInputStream(consumed, it.getInputStream()))
                }
            }
        } catch (e: IOException) {
            // The browser may drop a connection at any time. The class only, as the other listeners do.
            System.err.println("standin: www connection failed (${e::class.simpleName})")
        }
    }

    private fun answer(socket: Socket, input: InputStream) {
        val head = readHead(input) ?: return
        val location = redirect(head)
        val status = if (location != null) "301 Moved Permanently\r\nLocation: $location" else "404 Not Found"
        socket.getOutputStream().apply {
            write("HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray(Charsets.ISO_8859_1))
            flush()
        }
    }

    /** Where the request with [head] (request line and headers) is sent, or null when the site doesn't redirect it. */
    private fun redirect(head: List<String>): String? {
        val target = head.first().split(' ').getOrNull(1) ?: return null
        val uri = runCatching { URI(target) }.getOrNull() ?: return null
        val host = head.drop(1).firstOrNull { it.startsWith("host:", ignoreCase = true) }?.substringAfter(':')?.trim().orEmpty()
        return site.answer(host, uri.rawPath.orEmpty().ifEmpty { "/" }, uri.rawQuery)?.location
    }

    /** The lines up to the empty line that ends a request's head; null when the connection ends before it or the head is too long. */
    private fun readHead(input: InputStream): List<String>? {
        val text = StringBuilder()
        while (!text.endsWith("\r\n\r\n")) {
            val byte = input.read()
            if (byte == -1 || text.length >= MAX_HEAD) return null
            text.append(byte.toChar())
        }
        return text.trimEnd().split("\r\n")
    }

    private companion object {
        /** The first byte of a TLS connection: a handshake record. */
        const val TLS_HANDSHAKE = 0x16
        const val READ_TIMEOUT_MS = 30_000
        const val MAX_HEAD = 65_536
    }
}
