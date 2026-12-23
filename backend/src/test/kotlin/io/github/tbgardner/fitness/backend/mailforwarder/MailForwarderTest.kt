package io.github.tbgardner.fitness.backend.mailforwarder

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// PLAN-003/TASK-21: the mail forwarder (ARCH-003 D-6, §9).
class MailForwarderTest {
    private val contact = "contact@fiare.app"
    private val pmAddress = "pm-mailbox@example.com"
    private val message =
        "Received: from mx.example.org\r\nFrom: Sam Lifter <sam@example.org>\r\nTo: contact@fiare.app\r\nSubject: Hello there\r\n" +
            "DKIM-Signature: v=1; a=rsa\r\nMessage-ID: <x@example.org>\r\nContent-Type: text/plain\r\n\r\nBody line\r\n"

    private class Fakes(val objects: MutableMap<String, ByteArray>) {
        val sent = mutableListOf<Triple<String, String, String>>()
        val deleted = mutableListOf<String>()
        val logs = mutableListOf<String>()
        var failSend = false
        val store =
            object : MessageStore {
                override fun get(key: String) = objects.getValue(key)

                override fun delete(key: String) {
                    deleted += key
                    objects.remove(key)
                }
            }
    }

    private fun forwarder(f: Fakes) = MailForwarder(
        f.store,
        { "pm-mailbox@example.com" },
        { from, to, raw ->
            check(!f.failSend) { "boom pm-mailbox@example.com" }
            f.sent += Triple(from, to, String(raw, Charsets.ISO_8859_1))
        },
        contact,
    )

    private fun event(id: String = "abc123", virus: String? = "PASS") =
        """{"Records":[{"ses":{"mail":{"messageId":"$id"},"receipt":{"virusVerdict":{"status":"${virus ?: ""}"}}}}]}"""

    private fun run(raw: String, virus: String? = "PASS"): Fakes {
        val f = Fakes(mutableMapOf("inbound/abc123" to raw.toByteArray(Charsets.ISO_8859_1)))
        forwarder(f).handle(event(virus = virus), f.logs::add)
        return f
    }

    @Test
    fun forwardsFromTheContactAddressToThePmWithReplyToTheSenderAndDeletesAfterTheSend() {
        val f = run(message)
        val (from, to, raw) = f.sent.single()
        assertEquals(contact, from)
        assertEquals(pmAddress, to)
        assertTrue(raw.startsWith("From: \"sam@example.org via Fiare\" <contact@fiare.app>\r\nReply-To: sam@example.org\r\n"))
        assertTrue("Subject: Hello there\r\n" in raw)
        assertTrue(raw.endsWith("\r\n\r\nBody line\r\n"))
        assertFalse("DKIM-Signature" in raw || "Message-ID" in raw || "Sam Lifter" in raw)
        assertEquals(listOf("inbound/abc123"), f.deleted)
    }

    @Test
    fun usesTheSendersOwnReplyToWhenItHasOne() {
        val f = run(message.replace("To: contact", "Reply-To: \"Boss\" <boss@example.net>\r\nTo: contact"))
        assertTrue("\r\nReply-To: boss@example.net\r\n" in f.sent.single().third)
        assertEquals(1, Regex("Reply-To:").findAll(f.sent.single().third).count())
    }

    @Test
    fun keepsEveryValidAddressOfTheSendersReplyToList() {
        val f = run(message.replace("To: contact", "Reply-To: a@example.org, \"Doe, Jo\" <b@example.net>, junk\r\nTo: contact"))
        assertTrue("\r\nReply-To: a@example.org, b@example.net\r\n" in f.sent.single().third)
    }

    @Test
    fun aFailedDeleteAfterASendDoesNotRaiseSoSesDoesNotRetry() {
        val f = Fakes(mutableMapOf("inbound/abc123" to message.toByteArray()))
        val failingStore =
            object : MessageStore by f.store {
                override fun delete(key: String) = error("denied pm-mailbox@example.com")
            }
        val forwarder = MailForwarder(failingStore, { pmAddress }, { from, to, raw -> f.sent += Triple(from, to, String(raw)) }, contact)
        forwarder.handle(event(), f.logs::add)
        assertEquals(1, f.sent.size)
        assertEquals(listOf("mail forwarder: abc123: forwarded, delete failed (IllegalStateException)"), f.logs)
    }

    @Test
    fun anInvalidReplyToFallsBackToTheSender() {
        val f = run(message.replace("To: contact", "Reply-To: not an address\r\nTo: contact"))
        assertTrue("\r\nReply-To: sam@example.org\r\n" in f.sent.single().third)
    }

    @Test
    fun senderCannotAddHeadersThroughTheFromOrReplyToValue() {
        val evil = message.replace("From: Sam Lifter <sam@example.org>", "From: \"x\" <a@example.org>\r\n Bcc: evil@example.net")
            .replace("To: contact", "Reply-To: b@example.org\r\n Bcc: evil@example.net\r\nTo: contact")
        val raw = run(evil).sent.single().third
        assertFalse("Bcc" in raw)
        assertEquals(1, Regex("(?m)^From:").findAll(raw).count())
    }

    @Test
    fun displayNameIsEncodedAndHasNoLineBreaks() {
        assertEquals("\"a\\\"b\\\\c\"", MailForwarder.encodeDisplayName("a\"b\\c"))
        assertEquals("\"ab\"", MailForwarder.encodeDisplayName("a\r\nb"))
        val encoded = MailForwarder.encodeDisplayName("Zoë Ünïcode ".repeat(6) + "via Fiare\r\nBcc: x@example.net")
        assertTrue(encoded.startsWith("=?UTF-8?B?"))
        assertFalse("\r" in encoded || "\n" in encoded)
        assertTrue(encoded.split(" ").all { it.length <= 75 })
    }

    @Test
    fun messageWithoutAValidSenderIsStillForwardedWithoutReplyTo() {
        val raw = run(message.replace("From: Sam Lifter <sam@example.org>", "From: nobody")).sent.single().third
        assertTrue(raw.startsWith("From: \"unknown sender via Fiare\" <contact@fiare.app>\r\nReceived"))
        assertFalse("Reply-To" in raw)
    }

    @Test
    fun dropsAMessageWhoseVirusVerdictFailsAndSendsNothing() {
        val f = run(message, virus = "FAIL")
        assertTrue(f.sent.isEmpty())
        assertEquals(listOf("mail forwarder: abc123: dropped, virus verdict failed"), f.logs)
    }

    @Test
    fun forwardsSpamAndMessagesWithoutAVerdict() {
        assertEquals(1, run(message, virus = "GRAY").sent.size)
        assertEquals(1, run(message, virus = null).sent.size)
    }

    @Test
    fun aFailedSendKeepsTheMessageRaisesAndLogsNoAddress() {
        val f = Fakes(mutableMapOf("inbound/abc123" to message.toByteArray()))
        f.failSend = true
        assertFailsWith<MailForwarderException> { forwarder(f).handle(event(), f.logs::add) }
        assertTrue(f.deleted.isEmpty())
        assertTrue("abc123" in f.logs.single())
        assertFalse("example" in f.logs.single())
    }

    @Test
    fun logsOnlyTheMessageIdAndTheOutcome() {
        val f = run(message)
        assertEquals(listOf("mail forwarder: abc123: forwarded"), f.logs)
    }

    @Test
    fun rejectsAnEventWithoutAUsableMessageId() {
        val f = Fakes(mutableMapOf())
        assertFailsWith<MailForwarderException> { forwarder(f).handle(event(id = "../x"), f.logs::add) }
        assertFailsWith<MailForwarderException> { forwarder(f).handle("{}", f.logs::add) }
        assertTrue(f.sent.isEmpty())
    }
}
