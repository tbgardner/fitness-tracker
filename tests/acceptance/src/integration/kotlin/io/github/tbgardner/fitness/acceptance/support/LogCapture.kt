package io.github.tbgardner.fitness.acceptance.support

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.io.PrintStream
import kotlin.test.assertTrue

/** What a block wrote to the log, and what it returned. [toString] never shows the log: CI logs are public. */
class CapturedLog<T>(val result: T, val text: String) {
    override fun toString(): String = "CapturedLog(${text.length} characters)"
}

/**
 * A capture of a function's log output (TST-004 nfr_approach CP-004/NFR-2): a backend handler that runs in the test JVM writes its
 * log to standard output (Lambda's log) and standard error; this keeps what it wrote while [block] runs, and still passes it on.
 * One capture at a time: a mutex holds a second capture back until the first is done (they set the process's output streams).
 */
object LogCapture {
    private val lock = Mutex()

    suspend fun <T> capture(block: suspend () -> T): CapturedLog<T> = lock.withLock { captureNow(block) }

    private suspend fun <T> captureNow(block: suspend () -> T): CapturedLog<T> {
        val buffer = ByteArrayOutputStream()
        val out = System.out
        val err = System.err
        val tee = PrintStream(Tee(out, buffer), true)
        val teeErr = PrintStream(Tee(err, buffer), true)
        System.setOut(tee)
        System.setErr(teeErr)
        try {
            val result = block()
            tee.flush()
            teeErr.flush()
            return CapturedLog(result, buffer.toString(Charsets.UTF_8))
        } finally {
            System.setOut(out)
            System.setErr(err)
        }
    }

    /**
     * Fails when the log holds any of [secrets]: a token, a code, a secret, Apple's refresh token or an email (ARCH-004 §8). The
     * failure names only which entry (by [what]), never its value.
     */
    fun assertHolds(log: CapturedLog<*>, vararg secrets: Pair<String, String>) {
        secrets.forEach { (what, value) ->
            assertTrue(value.isEmpty() || !log.text.contains(value), "the function's log holds $what")
        }
    }

    private class Tee(private val first: OutputStream, private val second: OutputStream) : OutputStream() {
        override fun write(b: Int) {
            first.write(b)
            second.write(b)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            first.write(b, off, len)
            second.write(b, off, len)
        }

        override fun flush() {
            first.flush()
            second.flush()
        }
    }
}
