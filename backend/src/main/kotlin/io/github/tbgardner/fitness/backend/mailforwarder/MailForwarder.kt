package io.github.tbgardner.fitness.backend.mailforwarder

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.util.Base64

/** Prefix of the stored messages in the bucket: the receipt rule writes `inbound/<message id>` (ARCH-003 AP-1). */
const val INBOUND_PREFIX = "inbound/"

/** Reads a stored message and deletes it (ARCH-003 AP-1). */
interface MessageStore {
    fun get(key: String): ByteArray

    fun delete(key: String)
}

/** The address of the PM's mailbox, the SSM parameter `/fiare/prod/contact-forward-to` (ARCH-003 AP-2). */
fun interface ForwardAddress {
    fun get(): String
}

/** Sends a raw message through SES, from the contact address to [to]. */
fun interface MailSender {
    fun send(from: String, to: String, rawMessage: ByteArray)
}

/** Raised when a message could not be forwarded. It never carries an address, a subject or content. */
class MailForwarderException(message: String) : RuntimeException(message)

/**
 * The mail forwarder (ARCH-003 D-6, §9): SES invokes it for each message the receipt rule stored. It sends the message on to the
 * PM, From `"<original sender> via Fiare" <contact address>`, Reply-To the original sender (its own Reply-To when it has one), and
 * deletes the stored message after the send. It drops only messages whose virus verdict is FAIL. It logs the SES message id and the
 * outcome, never an address, a subject or content.
 */
class MailForwarder(
    private val store: MessageStore,
    private val forwardAddress: ForwardAddress,
    private val sender: MailSender,
    private val contactAddress: String,
) {
    /** Handles one SES event, given as the JSON SES sends; [log] receives one line per event. */
    fun handle(eventJson: String, log: (String) -> Unit) {
        val ses =
            try {
                Json.parseToJsonElement(eventJson).jsonObject["Records"]!!.jsonArray.first().jsonObject["ses"]!!.jsonObject
            } catch (_: Exception) {
                log("mail forwarder: unreadable event")
                throw MailForwarderException("unreadable event")
            }
        val messageId = ses.text("mail", "messageId")?.takeIf { MESSAGE_ID.matches(it) }
        if (messageId == null) {
            log("mail forwarder: event without a usable message id")
            throw MailForwarderException("event without a usable message id")
        }
        if (ses.text("receipt", "virusVerdict", "status") == "FAIL") {
            log("mail forwarder: $messageId: dropped, virus verdict failed")
            return
        }
        val key = INBOUND_PREFIX + messageId
        try {
            val raw = store.get(key)
            sender.send(contactAddress, forwardAddress.get(), rewrite(raw, contactAddress))
        } catch (e: Exception) {
            // The cause can name an address; only its class is logged. The message stays in the bucket for the lifecycle rule.
            log("mail forwarder: $messageId: failed (${e.javaClass.simpleName})")
            throw MailForwarderException("forwarding failed")
        }
        // The message is sent. A failed delete must not raise: SES would retry and the PM would get the message twice. The
        // lifecycle rule removes the object later.
        try {
            store.delete(key)
        } catch (e: Exception) {
            log("mail forwarder: $messageId: forwarded, delete failed (${e.javaClass.simpleName})")
            return
        }
        log("mail forwarder: $messageId: forwarded")
    }

    private fun JsonObject.text(vararg path: String): String? {
        var node: JsonObject = this
        for (name in path.dropLast(1)) node = node[name] as? JsonObject ?: return null
        return (node[path.last()] as? JsonPrimitive)?.contentOrNull
    }

    companion object {
        private val MESSAGE_ID = Regex("[A-Za-z0-9]{1,64}")
        private val ADDR_SPEC = Regex("[A-Za-z0-9.!#$%&'*+/=?^_`{|}~-]{1,64}@[A-Za-z0-9](?:[A-Za-z0-9.-]{0,253}[A-Za-z0-9])?")

        /** Headers that are replaced or that no longer hold once the message goes out from the contact address. */
        private val DROPPED_HEADERS =
            setOf("from", "reply-to", "sender", "return-path", "dkim-signature", "domainkey-signature", "message-id", "x-ses-outgoing")

        /**
         * Rewrites the headers of [raw]: a new From and Reply-To, the headers that no longer hold removed, every other header and
         * the whole body copied byte for byte. Header values copied from the message cannot add headers: the new ones are built
         * from a validated address only (see [encodeDisplayName]).
         */
        fun rewrite(raw: ByteArray, contactAddress: String): ByteArray {
            val text = String(raw, Charsets.ISO_8859_1)
            val end = Regex("\r?\n\r?\n").find(text)
            val headerText = if (end == null) text else text.substring(0, end.range.first)
            val rest = if (end == null) "" else text.substring(end.range.first)
            val fields = unfold(headerText)
            val from = fields.firstOrNull { it.first == "from" }?.second?.let(::firstAddress)
            val replyTo =
                fields.firstOrNull { it.first == "reply-to" }?.second?.let(::addresses)?.takeIf { it.isNotEmpty() }?.joinToString(", ")
                    ?: from
            val out = StringBuilder()
            out.append("From: ").append(formatFrom(from, contactAddress)).append("\r\n")
            if (replyTo != null) out.append("Reply-To: ").append(replyTo).append("\r\n")
            for ((name, _, lines) in fields) {
                if (name !in DROPPED_HEADERS) lines.forEach { out.append(it).append("\r\n") }
            }
            // Without a blank line the message has no body; SES needs the header section ended.
            val tail = if (end == null) "\r\n" else rest
            return (out.toString().removeSuffix("\r\n") + tail).toByteArray(Charsets.ISO_8859_1)
        }

        /** `"<sender> via Fiare" <contact>`, the display name encoded and free of line breaks. */
        fun formatFrom(sender: String?, contactAddress: String): String =
            encodeDisplayName("${sender ?: "unknown sender"} via Fiare") + " <$contactAddress>"

        /**
         * Encodes a display name for a header: line breaks and other control characters removed; plain ASCII goes in a quoted string
         * (quotes and backslashes escaped), anything else as RFC 2047 encoded words (UTF-8, base64).
         */
        fun encodeDisplayName(name: String): String {
            val clean = name.filter { !it.isISOControl() }.trim()
            if (clean.all { it.code in 0x20..0x7e }) {
                return "\"" + clean.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
            }
            val words = mutableListOf<String>()
            val chunk = StringBuilder()
            fun flush() {
                if (chunk.isNotEmpty()) {
                    words += "=?UTF-8?B?" + Base64.getEncoder().encodeToString(chunk.toString().toByteArray(Charsets.UTF_8)) + "?="
                    chunk.setLength(0)
                }
            }
            for (cp in clean.codePoints().toArray()) {
                val piece = String(Character.toChars(cp))
                if (chunk.toString().toByteArray(Charsets.UTF_8).size + piece.toByteArray(Charsets.UTF_8).size > 42) flush()
                chunk.append(piece)
            }
            flush()
            return words.joinToString(" ")
        }

        /** The first plain address of an address header value (`Name <a@b>`, `a@b`, a list), or null when none is valid. */
        fun firstAddress(value: String): String? {
            val candidate = Regex("<([^<>]*)>").find(value)?.groupValues?.get(1) ?: value.substringBefore(',')
            return candidate.trim().takeIf { ADDR_SPEC.matches(it) }
        }

        /** Every valid plain address of an address list header value, in order; the others are dropped. */
        fun addresses(value: String): List<String> = value.split(',').mapNotNull { part ->
            (Regex("<([^<>]*)>").find(part)?.groupValues?.get(1) ?: part).trim().takeIf { ADDR_SPEC.matches(it) }
        }

        /** Splits a header section into (lower-case name, unfolded value, the raw lines of the field). */
        private fun unfold(headerText: String): List<Triple<String, String, List<String>>> {
            val result = mutableListOf<Triple<String, String, MutableList<String>>>()
            for (line in headerText.split("\r\n", "\n")) {
                if (line.isEmpty()) continue
                if ((line.startsWith(" ") || line.startsWith("\t")) && result.isNotEmpty()) {
                    result.last().third += line
                } else {
                    result += Triple(line.substringBefore(':').trim().lowercase(), line.substringAfter(':', ""), mutableListOf(line))
                }
            }
            return result.map { (name, value, lines) ->
                Triple(name, (listOf(value) + lines.drop(1)).joinToString("") { it.replace("\r", "").replace("\n", "") }, lines)
            }
        }
    }
}
