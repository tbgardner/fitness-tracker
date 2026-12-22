package io.github.tbgardner.fitness.acceptance.e2eprod.support

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URI
import java.security.cert.X509Certificate
import java.time.Instant
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/*
 * The HTTP and HTTPS driver of the e2e-prod level (PLAN-003/TASK-5). One GET (or HEAD) per call, written over a socket so that a
 * redirect is never followed: the status and the Location header are what the cases read. It sends no body, no cookie and no
 * credential. For HTTPS it also reads the certificate the server presented, after the system's (or the stand-in's) trust and the
 * host name have accepted it.
 */

/** What one request got. [certificate] is set for HTTPS. [body] is empty when the server sent none. */
data class ProdResponse(
    val url: String,
    val status: Int,
    val headers: Map<String, String>,
    val body: String,
    val certificate: CertificateInfo?,
) {
    /** The `Location` header of a redirect, as sent (not resolved). */
    val location: String? get() = headers["location"]

    val isRedirect: Boolean get() = status in setOf(301, 302, 303, 307, 308)
}

/** The leaf certificate a host presented in a handshake that was accepted. */
data class CertificateInfo(
    val subject: String,
    val issuer: String,
    val dnsNames: List<String>,
    val notBefore: Instant,
    val notAfter: Instant,
    val protocol: String,
) {
    /** True when the certificate is valid at [now] and names [host] (an exact name or a `*.` wildcard over one label). */
    fun covers(host: String, now: Instant = Instant.now()): Boolean =
        now >= notBefore && now <= notAfter && dnsNames.any { matches(it, host) }

    private fun matches(pattern: String, host: String) = pattern.equals(host, ignoreCase = true) ||
        (pattern.startsWith("*.") && host.substringAfter('.', "").equals(pattern.drop(2), ignoreCase = true))
}

object ProdDriver {
    private const val TIMEOUT_MILLIS = 15_000

    /** A GET to [url] (http or https). A redirect is returned, not followed. */
    fun get(url: String, target: ProdTarget = ProdTarget.current): ProdResponse = request("GET", url, target)

    /** A GET to [url], or null when the connection is refused reset, timed out or closed before an answer (nothing served). An unknown host is thrown. */
    fun tryGet(url: String, target: ProdTarget = ProdTarget.current): ProdResponse? = try {
        get(url, target)
    } catch (e: java.net.UnknownHostException) {
        throw e // the host must resolve: an address without DNS proves nothing
    } catch (_: java.io.IOException) {
        null
    } catch (_: IllegalStateException) {
        null // no complete answer
    }

    /** A HEAD to [url]: the status and headers only. */
    fun head(url: String, target: ProdTarget = ProdTarget.current): ProdResponse = request("HEAD", url, target)

    /**
     * The hops from [url] to its final answer: each redirect is followed once the `Location` is read, up to [maxHops] requests.
     * The last response is not a redirect, or the list has [maxHops] entries.
     */
    fun follow(url: String, maxHops: Int = 5, target: ProdTarget = ProdTarget.current): List<ProdResponse> {
        val hops = mutableListOf<ProdResponse>()
        var next: String? = url
        while (next != null && hops.size < maxHops) {
            val response = get(next, target)
            hops += response
            next = if (response.isRedirect) response.location?.let { URI(response.url).resolve(it).toString() } else null
        }
        return hops
    }

    /** The certificate [host] presents on port 443. The handshake fails (an exception) when the trust or the host name refuses it. */
    fun certificate(host: String, target: ProdTarget = ProdTarget.current): CertificateInfo =
        checkNotNull(head("https://$host/", target).certificate) { "no certificate from $host" }

    private fun request(method: String, url: String, target: ProdTarget): ProdResponse {
        val uri = URI(url)
        val https = when (uri.scheme) {
            "https" -> true
            "http" -> false
            else -> error("only http and https addresses: $url")
        }
        val host = checkNotNull(uri.host) { "no host in $url" }
        val port = if (uri.port >= 0) {
            uri.port
        } else if (https) {
            443
        } else {
            80
        }
        val path = (uri.rawPath.ifEmpty { "/" }) + (uri.rawQuery?.let { "?$it" } ?: "")

        val plain = java.net.Socket()
        plain.soTimeout = TIMEOUT_MILLIS
        plain.connect(target.socketAddress(host, port), TIMEOUT_MILLIS)
        val socket = if (https) tlsOver(plain, host, port, target) else plain
        socket.use {
            val hostHeader = if (uri.port >= 0) "$host:$port" else host
            it.getOutputStream().write(
                (
                    "$method $path HTTP/1.1\r\nHost: $hostHeader\r\nUser-Agent: e2e-prod-check\r\nAccept: */*\r\n" +
                        "Connection: close\r\n\r\n"
                    ).toByteArray(),
            )
            it.getOutputStream().flush()
            val certificate = (it as? SSLSocket)?.let { tls -> certificateOf(tls) }
            return parse(url, it.getInputStream(), method == "HEAD", certificate)
        }
    }

    private fun tlsOver(plain: java.net.Socket, host: String, port: Int, target: ProdTarget): SSLSocket {
        val factory: SSLSocketFactory = target.sslContext()?.socketFactory ?: (SSLSocketFactory.getDefault() as SSLSocketFactory)
        val tls = factory.createSocket(plain, host, port, true) as SSLSocket
        tls.sslParameters =
            SSLParameters().apply {
                endpointIdentificationAlgorithm = "HTTPS" // the certificate must name the host
                protocols = arrayOf("TLSv1.3", "TLSv1.2")
            }
        tls.startHandshake()
        return tls
    }

    private fun certificateOf(tls: SSLSocket): CertificateInfo {
        val leaf = tls.session.peerCertificates.first() as X509Certificate
        val names = leaf.subjectAlternativeNames.orEmpty().filter { it[0] == 2 }.map { it[1].toString() }
        return CertificateInfo(
            subject = leaf.subjectX500Principal.name,
            issuer = leaf.issuerX500Principal.name,
            dnsNames = names,
            notBefore = leaf.notBefore.toInstant(),
            notAfter = leaf.notAfter.toInstant(),
            protocol = tls.session.protocol,
        )
    }

    private fun parse(url: String, input: InputStream, headOnly: Boolean, certificate: CertificateInfo?): ProdResponse {
        val raw = input.readAllBytes()
        val split = indexOfHeaderEnd(raw)
        check(split >= 0) { "no complete HTTP answer from $url" }
        val head = String(raw, 0, split, Charsets.ISO_8859_1).split("\r\n")
        val status = head.first().split(' ').getOrNull(1)?.toIntOrNull() ?: error("no status line from $url")
        val headers = head.drop(1).filter { ':' in it }.associate {
            it.substringBefore(':').trim().lowercase() to
                it.substringAfter(':').trim()
        }
        var body = raw.copyOfRange(split + 4, raw.size)
        if (!headOnly && headers["transfer-encoding"]?.contains("chunked", ignoreCase = true) == true) body = dechunk(body)
        return ProdResponse(url, status, headers, if (headOnly) "" else String(body, Charsets.UTF_8), certificate)
    }

    private fun indexOfHeaderEnd(bytes: ByteArray): Int {
        for (i in 0..bytes.size - 4) {
            if (bytes[i] == '\r'.code.toByte() &&
                bytes[i + 1] == '\n'.code.toByte() &&
                bytes[i + 2] == '\r'.code.toByte() &&
                bytes[i + 3] == '\n'.code.toByte()
            ) {
                return i
            }
        }
        return -1
    }

    private fun dechunk(bytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        var pos = 0
        while (pos < bytes.size) {
            var end = pos
            while (end + 1 < bytes.size && !(bytes[end] == '\r'.code.toByte() && bytes[end + 1] == '\n'.code.toByte())) end++
            val size = String(bytes, pos, end - pos, Charsets.ISO_8859_1).substringBefore(';').trim().toIntOrNull(16) ?: break
            if (size == 0) break
            out.write(bytes, end + 2, minOf(size, bytes.size - end - 2))
            pos = end + 2 + size + 2
        }
        return out.toByteArray()
    }
}
