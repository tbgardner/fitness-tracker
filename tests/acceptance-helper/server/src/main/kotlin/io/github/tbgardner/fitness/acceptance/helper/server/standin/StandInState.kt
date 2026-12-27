package io.github.tbgardner.fitness.acceptance.helper.server.standin

import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import io.github.tbgardner.fitness.acceptance.helper.CodeKind
import io.github.tbgardner.fitness.acceptance.helper.StoredCode
import io.github.tbgardner.fitness.acceptance.helper.server.CodeStore
import io.github.tbgardner.fitness.acceptance.helper.server.UserPoolAdmin
import java.math.BigInteger
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID

/** One account of the stand-in's user pool. The password is kept only for the stand-in's own run (test passwords, no real ones). */
class StandInUser(
    val username: String,
    val userId: String = UUID.randomUUID().toString(),
    var password: String,
    var privacyVersion: String?,
    val createdAt: Instant = Instant.now(),
    /** The account's email: the user name of a password account, and what the provider gave for a provider account. */
    val email: String = username,
) {
    var confirmed = false
    var enabled = true
    var salt: ByteArray = ByteArray(0)
    var verifier: BigInteger = BigInteger.ZERO
}

/**
 * The state of the local stand-in (PLAN-001/TASK-61): the user pool, the codes that Cognito would have emailed (the dev code
 * catcher's table of DES-001 §10), and the refresh tokens. Memory only; nothing leaves the process. Used by the fake Cognito, the
 * in-process API and the acceptance helper, so a code stored by a sign-up is the one the helper reads.
 */
class StandInState :
    CodeStore,
    UserPoolAdmin {
    private val users = HashMap<String, StandInUser>()
    private val codes = HashMap<String, MutableList<StoredCode>>()
    private val refreshTokens = HashMap<String, String>()
    private var lastStored = Instant.EPOCH
    private val random = SecureRandom()
    private val onDelete = mutableListOf<(StandInUser) -> Unit>()

    /** FLC-047: the stand-in's sign-ups since it started (it lives for one run, so this is its "month"). */
    @Volatile var signUps = 0
        private set

    /** Called after an account is removed (by the admin delete or by account deletion), so its data goes too. */
    fun onUserRemoved(action: (StandInUser) -> Unit) {
        onDelete += action
    }

    @Synchronized fun user(username: String): StandInUser? = users[username.lowercase()]

    @Synchronized fun userById(userId: String): StandInUser? = users.values.firstOrNull { it.userId == userId }

    /** False when the name is taken. */
    @Synchronized fun add(user: StandInUser): Boolean = (
        users.putIfAbsent(
            user.username.lowercase(),
            user,
        ) == null
        ).also { if (it) signUps++ }

    @Synchronized fun remove(username: String): Boolean {
        val user = users.remove(username.lowercase()) ?: return false
        refreshTokens.values.removeAll { it == user.username }
        onDelete.forEach { it(user) }
        return true
    }

    /** FLC-077: the user has not accepted the privacy notice any more. False when there was no version, or no user. */
    @Synchronized fun removePrivacyVersion(username: String): Boolean {
        val user = user(username) ?: return false
        return (user.privacyVersion != null).also { user.privacyVersion = null }
    }

    /** A new 6-digit code for [email], stored as the code catcher stores it (kind and a strictly increasing instant). */
    @Synchronized fun issueCode(email: String, kind: CodeKind): String {
        val code = random.nextInt(1_000_000).toString().padStart(6, '0')
        // Strictly increasing, so "a new code was stored" is always a changed storedAt.
        lastStored = maxOf(Instant.now(), lastStored.plusNanos(1_000))
        codes.getOrPut(key(email, kind)) { mutableListOf() } += StoredCode(code, SORTABLE.format(lastStored))
        return code
    }

    @Synchronized override fun newestCode(lowerCasedEmail: String, kind: CodeKind): StoredCode? = codes[
        key(
            lowerCasedEmail,
            kind,
        ),
    ]?.lastOrNull()

    @Synchronized override fun status(email: String): AccountStatus = when (user(email)?.confirmed) {
        null -> AccountStatus.NONE
        true -> AccountStatus.VERIFIED
        false -> AccountStatus.PENDING
    }

    override fun delete(email: String): Boolean = remove(email)

    override fun exists(username: String): Boolean = user(username) != null

    @Synchronized fun newRefreshToken(username: String): String = UUID.randomUUID().toString().replace(
        "-",
        "",
    ).also { refreshTokens[it] = username }

    @Synchronized fun refreshTokenUser(token: String): StandInUser? = refreshTokens[token]?.let { user(it) }

    @Synchronized fun revokeRefreshToken(token: String) {
        refreshTokens.remove(token)
    }

    private fun key(email: String, kind: CodeKind) = "${email.lowercase()}|${kind.name}"

    private companion object {
        val SORTABLE: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSSSS'Z'").withZone(ZoneOffset.UTC)
    }
}
