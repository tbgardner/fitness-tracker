package io.github.tbgardner.fitness.backend.codecatcher

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** A test user is a user whose email address ends in `@example.com`, letter case ignored (DES-001 §10). */
const val TEST_USER_EMAIL_SUFFIX = "@example.com"

/** Codes are kept 24 hours, Cognito's documented lifetime of a sign-up code, through DynamoDB TTL (DES-001 §10). */
val CODE_TIME_TO_LIVE: Duration = Duration.ofHours(24)

/** The kind of code, the prefix of the sort key (DES-001 §10). */
enum class CodeKind(val sortKeyPrefix: String) {
    /** Verification codes: `CustomEmailSender_SignUp` and `CustomEmailSender_ResendCode`. */
    VERIFY("VERIFY#"),

    /** Password-reset codes: `CustomEmailSender_ForgotPassword`. */
    RESET("RESET#"),
    ;

    companion object {
        /** The kind for a Cognito trigger source, or null for every trigger source the code catcher doesn't handle. */
        fun of(triggerSource: String?): CodeKind? = when (triggerSource) {
            "CustomEmailSender_SignUp", "CustomEmailSender_ResendCode" -> VERIFY
            "CustomEmailSender_ForgotPassword" -> RESET
            else -> null
        }
    }
}

/** One stored code: partition key = the lower-cased email, sort key = `<kind>#<utcInstant>` (DES-001 §10). */
data class CaughtCode(val email: String, val sortKey: String, val code: String, val triggerSource: String, val expiresAt: Instant) {
    override fun toString(): String = "CaughtCode(sortKey=$sortKey, triggerSource=$triggerSource, expiresAt=$expiresAt)"
}

/** Decrypts a code that Cognito encrypted with the dev stack's code key. */
fun interface CodeDecrypter {
    fun decrypt(encryptedCode: String): String
}

/** Writes a code to the table `fitness-test-codes-dev`. */
fun interface CodeStore {
    fun put(code: CaughtCode)
}

/**
 * Counts the dev user pool's sign-ups per calendar month in UTC (FLC-047, DES-001 §10): one more for [month] (`yyyy-MM`), kept
 * until [expiresAt]. Cognito bills users per calendar month; the acceptance tests stop signing up new users at a cap.
 */
fun interface SignUpCounter {
    fun count(month: String, expiresAt: Instant)
}

/** How long a month's sign-up count is kept (DynamoDB TTL), FLC-047. */
val SIGN_UP_COUNT_TIME_TO_LIVE: Duration = Duration.ofDays(400)

/** Raised when a code could not be caught. It carries no email address, code or message of the underlying error. */
class CodeCatcherException(message: String) : RuntimeException(message)

/**
 * The dev code catcher (DES-001 §10, §9): the Cognito custom email-sender trigger of the dev user pool. Cognito calls it instead of
 * sending any email. For a test user it stores the decrypted code; for any other address it stores nothing and sends nothing.
 * It logs only the trigger source and the outcome, never a code or an email address.
 */
class CodeCatcher(
    private val decrypter: CodeDecrypter,
    private val store: CodeStore,
    private val clock: Clock,
    private val signUps: SignUpCounter? = null,
) {
    /** Handles one trigger event, given as the JSON Cognito sends; [log] receives one line per event. */
    fun handle(eventJson: String, log: (String) -> Unit) {
        val event =
            try {
                CustomEmailSenderEvent.parse(eventJson)
            } catch (e: Exception) {
                log("code catcher: unreadable event (${e.javaClass.simpleName})")
                throw CodeCatcherException("code catcher: unreadable event")
            }
        val source = event.triggerSource ?: "unknown"
        // FLC-047: every sign-up in the dev pool is counted, whatever the address, before anything else; a failure to count is
        // logged and never keeps the code from being stored.
        if (event.triggerSource == SIGN_UP_TRIGGER && signUps != null) {
            try {
                val now = clock.instant()
                signUps.count(MONTH.format(now), now.plus(SIGN_UP_COUNT_TIME_TO_LIVE).truncatedTo(ChronoUnit.SECONDS))
                log("code catcher: $source: sign-up counted")
            } catch (e: Exception) {
                log("code catcher: $source: sign-up not counted (${e.javaClass.simpleName})")
            }
        }
        try {
            log("code catcher: $source: ${process(event)}")
        } catch (e: Exception) {
            log("code catcher: $source: failed (${e.javaClass.simpleName})")
            throw CodeCatcherException("code catcher: $source: failed")
        }
    }

    private fun process(event: CustomEmailSenderEvent): String {
        val kind = CodeKind.of(event.triggerSource) ?: return "not a code trigger, nothing stored"
        val email = event.email?.lowercase(Locale.ROOT)
        if (email == null || !email.endsWith(TEST_USER_EMAIL_SUFFIX)) return "not a test user, nothing stored"
        val encryptedCode = event.encryptedCode ?: return "no code in the event, nothing stored"
        val now = clock.instant()
        store.put(
            CaughtCode(
                email = email,
                sortKey = kind.sortKeyPrefix + UTC_INSTANT.format(now),
                code = decrypter.decrypt(encryptedCode),
                triggerSource = event.triggerSource!!,
                expiresAt = now.plus(CODE_TIME_TO_LIVE).truncatedTo(ChronoUnit.SECONDS),
            ),
        )
        return "${kind.name} code stored"
    }

    companion object {
        /** The trigger source of a new user's sign-up (FLC-047). */
        const val SIGN_UP_TRIGGER = "CustomEmailSender_SignUp"

        /** The month of a sign-up, in UTC: the sort key of its count (FLC-047). */
        val MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM", Locale.ROOT).withZone(ZoneOffset.UTC)

        /** Fixed-width UTC instant, so sort keys of one kind sort by time and the newest comes first in a descending query. */
        val UTC_INSTANT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT).withZone(ZoneOffset.UTC)
    }
}
