package io.github.tbgardner.fitness.backend.mailforwarder

import software.amazon.awssdk.services.sesv2.SesV2Client
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest
import software.amazon.awssdk.services.sesv2.model.SendEmailResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// FLC-067: the request the mail forwarder sends to SES (ARCH-003 D-6).
class SesMailSenderTest {
    private class FakeSes : SesV2Client {
        val requests = mutableListOf<SendEmailRequest>()

        override fun sendEmail(request: SendEmailRequest): SendEmailResponse {
            requests += request
            return SendEmailResponse.builder().build()
        }

        override fun serviceName() = "ses"

        override fun close() = Unit
    }

    @Test
    fun theSenderIsTheMessagesOwnFromHeaderSoItsNameIsKept() {
        val ses = FakeSes()
        val raw = "From: \"sam@example.org via Fiare\" <contact@fiare.app>\r\nSubject: Hello\r\n\r\nBody\r\n"
        SesMailSender(ses).send("pm-mailbox@example.com", raw.toByteArray())
        val request = ses.requests.single()
        // A FromEmailAddress would replace the From header, and its bare address has no name.
        assertNull(request.fromEmailAddress())
        assertEquals(listOf("pm-mailbox@example.com"), request.destination().toAddresses())
        assertEquals(raw, request.content().raw().data().asUtf8String())
    }
}
