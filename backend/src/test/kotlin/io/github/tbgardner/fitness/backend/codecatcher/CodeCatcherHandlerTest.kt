package io.github.tbgardner.fitness.backend.codecatcher

import com.amazonaws.encryptionsdk.exception.BadCiphertextException
import com.amazonaws.services.lambda.runtime.ClientContext
import com.amazonaws.services.lambda.runtime.CognitoIdentity
import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.LambdaLogger
import java.io.ByteArrayOutputStream
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

// PLAN-001/TASK-9: the Lambda entry point and the DynamoDB item of the dev code catcher (DES-001 §10).
class CodeCatcherHandlerTest {
    @Test
    fun handlerPassesTheEventToTheCatcherAndLogsToTheLambdaLogger() {
        val stored = mutableListOf<CaughtCode>()
        val catcher = CodeCatcher({ "120934" }, { stored += it }, Clock.fixed(Instant.parse("2026-12-02T08:00:00Z"), ZoneOffset.UTC))
        val logged = StringBuilder()
        val output = ByteArrayOutputStream()
        val event =
            """{"triggerSource":"CustomEmailSender_ResendCode","request":{"code":"AQID","userAttributes":{"email":"lifter@example.com"}}}"""

        CodeCatcherHandler { catcher }.handleRequest(event.byteInputStream(), output, FakeContext(logged))

        assertEquals("VERIFY#2026-12-02T08:00:00.000Z", stored.single().sortKey)
        assertEquals("code catcher: CustomEmailSender_ResendCode: VERIFY code stored\n", logged.toString())
        assertEquals(0, output.size())
    }

    @Test
    fun itemHasTheEmailAsPartitionKeyTheKindAndInstantAsSortKeyTheCodeTheTriggerSourceAndTheTtl() {
        val item =
            DynamoDbCodeStore.itemOf(
                CaughtCode(
                    email = "lifter@example.com",
                    sortKey = "RESET#2026-12-02T08:00:00.000Z",
                    code = "120934",
                    triggerSource = "CustomEmailSender_ForgotPassword",
                    expiresAt = Instant.parse("2026-12-03T08:00:00Z"),
                ),
            )

        assertEquals(setOf("PK", "SK", "code", "triggerSource", "expiresAt"), item.keys)
        assertEquals("lifter@example.com", item.getValue("PK").s())
        assertEquals("RESET#2026-12-02T08:00:00.000Z", item.getValue("SK").s())
        assertEquals("120934", item.getValue("code").s())
        assertEquals("CustomEmailSender_ForgotPassword", item.getValue("triggerSource").s())
        assertEquals(Instant.parse("2026-12-03T08:00:00Z").epochSecond.toString(), item.getValue("expiresAt").n())
    }

    @Test
    fun kmsDecrypterLoadsTheEncryptionSdkAndRejectsAMessageThatIsNotAnEncryptionSdkMessage() {
        val decrypter = KmsCodeDecrypter("arn:aws:kms:eu-central-1:000000000000:key/00000000-0000-4000-8000-000000000000")

        assertFailsWith<BadCiphertextException> { decrypter.decrypt("AQID") }
    }

    @Test
    fun sortKeysOfOneKindSortByTime() {
        val instants = listOf("2026-12-02T08:00:00Z", "2026-12-02T08:00:00.1Z", "2026-12-02T08:00:00.010Z", "2026-12-02T08:00:01Z")
        val keys = instants.map { CodeCatcher.UTC_INSTANT.format(Instant.parse(it)) }

        assertEquals(keys.sortedBy { Instant.parse(it) }, keys.sorted())
        assertTrue(keys.all { it.length == "2026-12-02T08:00:00.000Z".length })
    }

    private class FakeContext(private val sink: StringBuilder) : Context {
        override fun getLogger(): LambdaLogger = object : LambdaLogger {
            override fun log(message: String) {
                sink.append(message)
            }

            override fun log(message: ByteArray) {
                sink.append(message.decodeToString())
            }
        }

        override fun getAwsRequestId() = "request"

        override fun getLogGroupName() = "group"

        override fun getLogStreamName() = "stream"

        override fun getFunctionName() = "code-catcher"

        override fun getFunctionVersion() = "\$LATEST"

        override fun getInvokedFunctionArn() = "arn:aws:lambda:eu-central-1:000000000000:function:code-catcher"

        override fun getIdentity(): CognitoIdentity? = null

        override fun getClientContext(): ClientContext? = null

        override fun getRemainingTimeInMillis() = 30_000

        override fun getMemoryLimitInMB() = 512
    }
}
