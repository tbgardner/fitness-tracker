package io.github.tbgardner.fitness.backend.codecatcher

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// PLAN-001/TASK-9 DoD: unit tests of the dev code catcher (DES-001 §9, §10).
class CodeCatcherTest {
    private val now = Instant.parse("2026-12-02T10:15:30.123456Z")
    private val encrypted = "ZW5jcnlwdGVkLWNvZGU="
    private val code = "482913"

    private val stored = mutableListOf<CaughtCode>()
    private val decrypted = mutableListOf<String>()
    private val logs = mutableListOf<String>()
    private val catcher =
        CodeCatcher(
            decrypter = {
                decrypted += it
                code
            },
            store = { stored += it },
            clock = Clock.fixed(now, ZoneOffset.UTC),
        )

    private fun event(triggerSource: String, email: String) = """
        {"version":"1","triggerSource":"$triggerSource","region":"eu-central-1","userPoolId":"eu-central-1_Example",
         "userName":"5f0c2a8e-0000-4000-8000-000000000001","callerContext":{"awsSdkVersion":"aws-sdk-unknown-unknown","clientId":"exampleclient"},
         "request":{"type":"customEmailSenderRequestV1","code":"$encrypted","clientMetadata":{},
                    "userAttributes":{"sub":"5f0c2a8e-0000-4000-8000-000000000001","email":"$email","email_verified":"false",
                                      "custom:privacy_version":"2026-11-01"}},
         "response":{}}
    """.trimIndent()

    private fun handle(triggerSource: String, email: String) = catcher.handle(event(triggerSource, email)) { logs += it }

    @Test
    fun signUpCodeOfATestUserIsStoredUnderTheLowerCasedEmailWithVerifyAndA24HourTtl() {
        handle("CustomEmailSender_SignUp", "Lifter.One+Sign-Up@Example.COM")

        assertEquals(
            listOf(
                CaughtCode(
                    email = "lifter.one+sign-up@example.com",
                    sortKey = "VERIFY#2026-12-02T10:15:30.123Z",
                    code = code,
                    triggerSource = "CustomEmailSender_SignUp",
                    expiresAt = Instant.parse("2026-12-03T10:15:30Z"),
                ),
            ),
            stored,
        )
        assertEquals(listOf(encrypted), decrypted)
    }

    @Test
    fun resendCodeOfATestUserIsStoredWithVerify() {
        handle("CustomEmailSender_ResendCode", "lifter.two@example.com")

        assertEquals(1, stored.size)
        assertEquals("lifter.two@example.com", stored.single().email)
        assertEquals("VERIFY#2026-12-02T10:15:30.123Z", stored.single().sortKey)
        assertEquals("CustomEmailSender_ResendCode", stored.single().triggerSource)
        assertEquals(now.plusSeconds(24 * 3600).epochSecond, stored.single().expiresAt.epochSecond)
    }

    @Test
    fun forgotPasswordCodeOfATestUserIsStoredWithReset() {
        handle("CustomEmailSender_ForgotPassword", "LIFTER.THREE@EXAMPLE.COM")

        assertEquals(1, stored.size)
        assertEquals("lifter.three@example.com", stored.single().email)
        assertEquals("RESET#2026-12-02T10:15:30.123Z", stored.single().sortKey)
        assertEquals(code, stored.single().code)
        assertEquals("CustomEmailSender_ForgotPassword", stored.single().triggerSource)
        assertEquals(now.plusSeconds(24 * 3600).epochSecond, stored.single().expiresAt.epochSecond)
    }

    @Test
    fun nothingIsStoredOrDecryptedForAnyOtherAddress() {
        val others =
            listOf(
                "lifter@example.org",
                "lifter@sub.example.com",
                "lifter@example.com.test",
                "lifter@notexample.com",
                "example.com@example.net",
                "",
            )
        for (source in listOf("CustomEmailSender_SignUp", "CustomEmailSender_ResendCode", "CustomEmailSender_ForgotPassword")) {
            for (email in others) handle(source, email)
        }

        assertTrue(stored.isEmpty())
        assertTrue(decrypted.isEmpty())
    }

    @Test
    fun nothingIsStoredForTriggerSourcesOtherThanSignUpResendCodeAndForgotPassword() {
        for (source in listOf(
            "CustomEmailSender_AdminCreateUser",
            "CustomEmailSender_UpdateUserAttribute",
            "CustomEmailSender_VerifyUserAttribute",
            "CustomEmailSender_AccountTakeOverNotification",
            "CustomEmailSender_Authentication",
        )) {
            handle(source, "lifter@example.com")
        }

        assertTrue(stored.isEmpty())
        assertTrue(decrypted.isEmpty())
    }

    @Test
    fun nothingIsStoredForAnEventWithoutEmailOrCode() {
        catcher.handle("""{"triggerSource":"CustomEmailSender_SignUp","request":{"userAttributes":{}}}""") { logs += it }
        catcher.handle(
            """{"triggerSource":"CustomEmailSender_SignUp","request":{"userAttributes":{"email":"lifter@example.com"}}}""",
        ) { logs += it }

        assertTrue(stored.isEmpty())
    }

    @Test
    fun noCodeOrEmailAddressIsLogged() {
        handle("CustomEmailSender_SignUp", "Lifter.Log@Example.com")
        handle("CustomEmailSender_ForgotPassword", "lifter.log@example.com")
        handle("CustomEmailSender_SignUp", "lifter.log@example.org")
        handle("CustomEmailSender_AdminCreateUser", "lifter.log@example.com")

        assertEquals(4, logs.size)
        assertNoSecrets(logs, "lifter.log", code, encrypted)
    }

    @Test
    fun aFailureLogsAndRaisesNoCodeOrEmailAddress() {
        val failing =
            CodeCatcher(
                decrypter = { code },
                store = { throw IllegalStateException("could not write ${it.email} ${it.code}") },
                clock = Clock.fixed(now, ZoneOffset.UTC),
            )

        val error =
            assertFailsWith<CodeCatcherException> {
                failing.handle(event("CustomEmailSender_SignUp", "lifter.fail@example.com")) { logs += it }
            }

        assertEquals(null, error.cause)
        assertNoSecrets(logs + listOfNotNull(error.message), "lifter.fail", code, encrypted)
    }

    @Test
    fun anUnreadableEventLogsAndRaisesNoPartOfTheEvent() {
        val unreadable =
            """{"triggerSource":"CustomEmailSender_SignUp","request":{"code":"$encrypted",""" +
                """"userAttributes":{"email":"lifter.bad@example.com"""

        val error = assertFailsWith<CodeCatcherException> { catcher.handle(unreadable) { logs += it } }

        assertEquals(null, error.cause)
        assertNoSecrets(logs + listOfNotNull(error.message), "lifter.bad", code, encrypted)
        assertTrue(stored.isEmpty())
    }

    @Test
    fun caughtCodeAndEventDoNotPrintTheCodeOrEmail() {
        handle("CustomEmailSender_SignUp", "lifter.print@example.com")
        val printed =
            listOf(
                stored.single().toString(),
                CustomEmailSenderEvent.parse(event("CustomEmailSender_SignUp", "lifter.print@example.com")).toString(),
            )

        assertNoSecrets(printed, "lifter.print", code, encrypted)
    }

    private fun assertNoSecrets(lines: List<String>, vararg secrets: String) {
        for (line in lines) {
            for (secret in secrets) assertFalse(line.contains(secret, ignoreCase = true), "logged: $secret")
            assertFalse(line.contains("@"), "an email address was logged")
        }
    }

    // FLC-047: every sign-up is counted per UTC month, whatever the address; nothing else is; counting never blocks the code.
    private val counted = mutableListOf<Pair<String, Instant>>()
    private fun countingCatcher(counter: SignUpCounter) =
        CodeCatcher(decrypter = { code }, store = { stored += it }, clock = Clock.fixed(now, ZoneOffset.UTC), signUps = counter)

    @Test
    fun aSignUpIsCountedInItsUtcMonthForAnyAddress() {
        val catcher = countingCatcher { month, expiresAt -> counted += month to expiresAt }
        catcher.handle(event("CustomEmailSender_SignUp", "lifter@example.com")) { logs += it }
        catcher.handle(event("CustomEmailSender_SignUp", "someone@gmail.com")) { logs += it }

        assertEquals(listOf("2026-12", "2026-12"), counted.map { it.first })
        assertEquals(Instant.parse("2028-01-06T10:15:30Z"), counted.first().second)
        assertEquals(1, stored.size)
    }

    @Test
    fun resendAndForgotPasswordAreNotCounted() {
        val catcher = countingCatcher { month, expiresAt -> counted += month to expiresAt }
        catcher.handle(event("CustomEmailSender_ResendCode", "lifter@example.com")) { logs += it }
        catcher.handle(event("CustomEmailSender_ForgotPassword", "lifter@example.com")) { logs += it }

        assertTrue(counted.isEmpty())
        assertEquals(2, stored.size)
    }

    @Test
    fun aFailedCountIsLoggedAndTheCodeIsStillStored() {
        val catcher = countingCatcher { _, _ -> throw IllegalStateException("throttled") }
        catcher.handle(event("CustomEmailSender_SignUp", "lifter@example.com")) { logs += it }

        assertEquals(1, stored.size)
        assertTrue(logs.any { it.contains("sign-up not counted (IllegalStateException)") })
        assertFalse(logs.any { it.contains("lifter@example.com") })
    }
}
