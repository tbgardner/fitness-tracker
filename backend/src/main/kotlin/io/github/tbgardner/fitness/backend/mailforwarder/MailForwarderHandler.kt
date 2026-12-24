package io.github.tbgardner.fitness.backend.mailforwarder

import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.RequestStreamHandler
import software.amazon.awssdk.core.SdkBytes
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.sesv2.SesV2Client
import software.amazon.awssdk.services.sesv2.model.EmailContent
import software.amazon.awssdk.services.ssm.SsmClient
import java.io.InputStream
import java.io.OutputStream

/** Environment variable with the name of the bucket that holds the received messages (set by the CDK stack). */
const val ENV_MAIL_BUCKET = "MAIL_BUCKET"

/** The contact address, the From address of forwarded mail (ARCH-003 §3.1). A constant: the function's environment holds no address. */
const val CONTACT_ADDRESS = "contact@fiare.app"

/** The SSM parameter with the PM's mailbox address (ARCH-003 §3.1, AP-2). */
const val FORWARD_TO_PARAMETER = "/fiare/prod/contact-forward-to"

/** Lambda entry point: `io.github.tbgardner.fitness.backend.mailforwarder.MailForwarderHandler`. SES expects no response. */
class MailForwarderHandler(private val forwarder: () -> MailForwarder) : RequestStreamHandler {
    constructor() : this({ defaultForwarder })

    override fun handleRequest(input: InputStream, output: OutputStream, context: Context) {
        forwarder().handle(input.readBytes().decodeToString()) { context.logger.log(it + "\n") }
    }

    private companion object {
        val defaultForwarder: MailForwarder by lazy {
            MailForwarder(
                store = S3MessageStore(S3Client.create(), checkNotNull(System.getenv(ENV_MAIL_BUCKET)) { "$ENV_MAIL_BUCKET is not set" }),
                forwardAddress = SsmForwardAddress(SsmClient.create(), FORWARD_TO_PARAMETER),
                sender = SesMailSender(SesV2Client.create()),
                contactAddress = CONTACT_ADDRESS,
            )
        }
    }
}

/** AP-1: GetObject and DeleteObject on `inbound/<message id>`, nothing else. */
class S3MessageStore(private val client: S3Client, private val bucket: String) : MessageStore {
    override fun get(key: String): ByteArray = client.getObjectAsBytes { it.bucket(bucket).key(key) }.asByteArray()

    override fun delete(key: String) {
        client.deleteObject { it.bucket(bucket).key(key) }
    }
}

/** AP-2: GetParameter on the one parameter. */
class SsmForwardAddress(private val client: SsmClient, private val name: String) : ForwardAddress {
    override fun get(): String = client.getParameter { it.name(name) }.parameter().value().trim()
}

/**
 * Sends the rewritten message as it is (SES v2 raw content). Its From header has the sender's name and an address of the verified
 * `fiare.app` identity. The request sets no FromEmailAddress: SES would use it instead of that header and the name would be lost.
 */
class SesMailSender(private val client: SesV2Client) : MailSender {
    override fun send(to: String, rawMessage: ByteArray) {
        client.sendEmail { request ->
            request.destination { it.toAddresses(to) }
                .content(EmailContent.builder().raw { it.data(SdkBytes.fromByteArray(rawMessage)) }.build())
        }
    }
}
