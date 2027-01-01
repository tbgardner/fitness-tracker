package io.github.tbgardner.fitness.shared.auth

import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock

/** An access token is refreshed when it expires within this time (DES-001 §3.1, accessToken). */
private const val REFRESH_MARGIN_SECONDS = 60L

private const val PRIVACY_NOTICE_ATTRIBUTE = "custom:privacy_version"

/** What is written over tokens that can't be deleted: without a refresh token nobody is signed in. */
private val NO_TOKENS = StoredTokens(accessToken = "", idToken = "", refreshToken = "")

/** The [CognitoClient] of DES-001 §3.1. The HTTP [engine], the [clock] and the [log] are replaced in unit tests. */
internal class DefaultCognitoClient(
    private val config: CognitoConfig,
    private val tokenStorage: TokenStorage,
    engine: HttpClientEngine? = null,
    private val clock: Clock = Clock.System,
    private val log: (String) -> Unit = ::println,
) : CognitoClient {
    private val api = CognitoApi(config.region, engine)
    private val state = MutableStateFlow<SessionState>(SessionState.SignedOut)
    override val session: StateFlow<SessionState> = state.asStateFlow()

    /** Guards the token storage and the session state, so that a refresh never brings back a signed-out user's tokens. */
    private val tokens = Mutex()

    init {
        // "At start-up the client reads the token storage". UNDISPATCHED: the platform storages don't suspend, so the session
        // is set before the constructor returns.
        CoroutineScope(Dispatchers.Unconfined).launch(start = CoroutineStart.UNDISPATCHED) {
            tokens.withLock {
                try {
                    val stored = tokenStorage.read()
                    if (stored != null && stored.refreshToken.isNotEmpty()) state.value = signedIn(stored)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logUnexpected("TokenStorage")
                }
            }
        }
    }

    override suspend fun signUp(
        email: String,
        password: String,
        privacyNoticeVersion: String,
    ): AuthResult<AuthSuccess.PendingVerification> = attempt(CognitoOperation.SignUp) {
        api.call(
            "SignUp",
            request {
                put("Username", email)
                put("Password", password)
                putJsonArray("UserAttributes") {
                    addJsonObject {
                        put("Name", "email")
                        put("Value", email)
                    }
                    addJsonObject {
                        put("Name", PRIVACY_NOTICE_ATTRIBUTE)
                        put("Value", privacyNoticeVersion)
                    }
                }
            },
        )
        AuthSuccess.PendingVerification
    }

    override suspend fun confirmSignUpAndSignIn(
        email: String,
        code: String,
        password: String,
    ): AuthResult<AuthSuccess.SignUpConfirmation> {
        val confirmed = confirmSignUp(email, code)
        if (confirmed is AuthResult.Failure) return confirmed
        // The account is verified now. If the sign-in step fails for any reason, the result is *verified* (DES-001 §3.1).
        return when (signIn(email, password)) {
            is AuthResult.Success -> AuthResult.Success(AuthSuccess.SignedIn)
            is AuthResult.Failure -> AuthResult.Success(AuthSuccess.Verified)
        }
    }

    override suspend fun confirmSignUp(email: String, code: String): AuthResult<AuthSuccess.Verified> =
        attempt(CognitoOperation.ConfirmSignUp) {
            api.call(
                "ConfirmSignUp",
                request {
                    put("Username", email)
                    put("ConfirmationCode", code)
                },
            )
            AuthSuccess.Verified
        }

    override suspend fun resendCode(email: String): AuthResult<AuthSuccess.CodeSent> =
        attempt(CognitoOperation.ResendCode, codeSent = AuthSuccess.CodeSent) {
            api.call("ResendConfirmationCode", request { put("Username", email) })
            AuthSuccess.CodeSent
        }

    override suspend fun signIn(email: String, password: String): AuthResult<AuthSuccess.SignedIn> = attempt(CognitoOperation.SignIn) {
        val result = api.srpSignIn(config, email, password, clock)
        val received =
            tokensOf(result, refreshToken = result.string("RefreshToken") ?: throw CognitoException("UnreadableAnswer"))
        tokens.withLock {
            tokenStorage.write(received)
            state.value = signedIn(received)
        }
        AuthSuccess.SignedIn
    }

    /** The tokens of a provider sign-in (ARCH-004 §3.1 completeProviderSignIn): stored and signed in, as after [signIn]. */
    internal suspend fun adoptTokens(received: StoredTokens) {
        tokens.withLock {
            tokenStorage.write(received)
            state.value = signedIn(received)
        }
    }

    override suspend fun signOut(): AuthResult<AuthSuccess.SignedOut> = tokens.withLock {
        // The login is forgotten first, so that nothing that interrupts the revocation (a closing tab) leaves it behind.
        val refreshToken = storedRefreshToken()
        try {
            val discarded = discardTokens()
            state.value = SessionState.SignedOut
            revoke(refreshToken)
            if (discarded) AuthResult.Success(AuthSuccess.SignedOut) else AuthResult.Failure(AuthError.Unexpected)
        } finally {
            state.value = SessionState.SignedOut
        }
    }

    /**
     * Deletes the stored tokens. A storage that can't delete them gets empty ones written over them, so that a later start-up
     * can't bring back a session that has ended. False when neither works.
     */
    private suspend fun discardTokens(): Boolean = tryStorage { tokenStorage.clear() } || tryStorage { tokenStorage.write(NO_TOKENS) }

    private suspend fun tryStorage(block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logUnexpected("TokenStorage")
        false
    }

    private suspend fun storedRefreshToken(): String? = try {
        tokenStorage.read()?.refreshToken?.takeIf { it.isNotEmpty() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Unreadable storage: nothing more can be done here.
        null
    }

    /** Revokes the refresh token if it can: the local sign-out happens anyway (DES-001 §3.1, signOut). */
    private suspend fun revoke(refreshToken: String?) {
        if (refreshToken == null) return
        try {
            api.call("RevokeToken", request { put("Token", refreshToken) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: CognitoException) {
            logUnexpected(e.code)
        } catch (e: Exception) {
            // Offline: nothing more can be done here.
        }
    }

    override suspend fun startPasswordReset(email: String): AuthResult<AuthSuccess.CodeSent> =
        attempt(CognitoOperation.StartPasswordReset, codeSent = AuthSuccess.CodeSent) {
            api.call("ForgotPassword", request { put("Username", email) })
            AuthSuccess.CodeSent
        }

    override suspend fun confirmPasswordReset(email: String, code: String, newPassword: String): AuthResult<AuthSuccess.PasswordChanged> =
        attempt(CognitoOperation.ConfirmPasswordReset) {
            api.call(
                "ConfirmForgotPassword",
                request {
                    put("Username", email)
                    put("ConfirmationCode", code)
                    put("Password", newPassword)
                },
            )
            AuthSuccess.PasswordChanged
        }

    override suspend fun accessToken(): AuthResult<AccessToken> = tokens.withLock {
        try {
            val stored = tokenStorage.read()
            when {
                // Nobody is signed in: there is no token to give or to refresh.
                stored == null || stored.refreshToken.isEmpty() -> {
                    state.value = SessionState.SignedOut
                    AuthResult.Failure(AuthError.SessionExpired)
                }
                isFresh(stored.accessToken) -> AuthResult.Success(AccessToken(stored.accessToken))
                else -> refresh(stored)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logUnexpected("TokenStorage")
            AuthResult.Failure(AuthError.Unexpected)
        }
    }

    override suspend fun storageChanged(): StorageChange = tokens.withLock {
        val current = state.value as? SessionState.SignedIn ?: return@withLock StorageChange.Unchanged
        val stored =
            try {
                tokenStorage.read()?.takeIf { it.refreshToken.isNotEmpty() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logUnexpected("TokenStorage")
                return@withLock StorageChange.Unchanged
            }
        when {
            // Another tab logged out: nothing is asked of Cognito, and the other tab already revoked the token.
            stored == null -> {
                state.value = SessionState.SignedOut
                StorageChange.SignedOut
            }
            signedIn(stored).userId != current.userId -> StorageChange.OtherUser
            else -> StorageChange.Unchanged
        }
    }

    private suspend fun refresh(stored: StoredTokens): AuthResult<AccessToken> {
        val result =
            try {
                api.call(
                    "InitiateAuth",
                    request {
                        put("AuthFlow", "REFRESH_TOKEN_AUTH")
                        putJsonObject("AuthParameters") { put("REFRESH_TOKEN", stored.refreshToken) }
                    },
                )["AuthenticationResult"] as? JsonObject ?: throw CognitoException("UnreadableAnswer")
            } catch (e: CognitoUnreachableException) {
                return AuthResult.Failure(AuthError.Network)
            } catch (e: CognitoException) {
                return refreshFailure(e)
            }
        // Cognito gives no new refresh token here: the stored one stays.
        val received =
            try {
                tokensOf(result, refreshToken = result.string("RefreshToken") ?: stored.refreshToken)
            } catch (e: CognitoException) {
                logUnexpected(e.code)
                return AuthResult.Failure(AuthError.Unexpected)
            }
        // A refresh never moves the end of the login, and keeps nothing for a login that ended while it was answering.
        if (!tokenStorage.update(received, usedRefreshToken = stored.refreshToken)) return loginChangedDuringRefresh()
        state.value = signedIn(received)
        return AuthResult.Success(AccessToken(received.accessToken))
    }

    /** The stored refresh token is not the one that was used: the user logged out, or another login replaced it. */
    private suspend fun loginChangedDuringRefresh(): AuthResult.Failure {
        val current = tokenStorage.read()
        if (current == null || current.refreshToken.isEmpty()) {
            state.value = SessionState.SignedOut
            return AuthResult.Failure(AuthError.SessionExpired)
        }
        state.value = signedIn(current)
        return AuthResult.Failure(AuthError.Unexpected)
    }

    private suspend fun refreshFailure(e: CognitoException): AuthResult.Failure {
        // The refresh token is rejected: revoked, expired, or its user is gone.
        if (e.code == "NotAuthorizedException" || e.code == "UserNotFoundException") {
            state.value = SessionState.SignedOut
            discardTokens()
            return AuthResult.Failure(AuthError.SessionExpired)
        }
        val error = authErrorOf(CognitoOperation.TokenRefresh, e.code)
        if (error == AuthError.TooManyAttempts) return AuthResult.Failure(error)
        logUnexpected(e.code)
        return AuthResult.Failure(AuthError.Unexpected)
    }

    private fun isFresh(accessToken: String): Boolean {
        val expiresAt = (jwtClaims(accessToken)?.get("exp") as? JsonPrimitive)?.longOrNull ?: return false
        return expiresAt - clock.now().epochSeconds > REFRESH_MARGIN_SECONDS
    }

    private fun tokensOf(result: JsonObject, refreshToken: String): StoredTokens {
        val accessToken = result.string("AccessToken") ?: throw CognitoException("UnreadableAnswer")
        val idToken = result.string("IdToken") ?: throw CognitoException("UnreadableAnswer")
        val claims = jwtClaims(idToken)
        val userId = claims?.string("sub") ?: throw CognitoException("UnreadableAnswer")
        val email = claims.string("email") ?: throw CognitoException("UnreadableAnswer")
        return StoredTokens(accessToken, idToken, refreshToken, userId, email)
    }

    private fun signedIn(stored: StoredTokens): SessionState.SignedIn {
        if (stored.userId.isNotEmpty()) return SessionState.SignedIn(stored.userId, stored.email)
        val claims = jwtClaims(stored.idToken)
        return SessionState.SignedIn(claims?.string("sub").orEmpty(), claims?.string("email").orEmpty())
    }

    private fun request(fields: JsonObjectBuilder.() -> Unit): JsonObject = buildJsonObject {
        put("ClientId", config.appClientId)
        fields()
    }

    /** Runs [block] and turns its failure into the auth error of [operation], or into [codeSent] where that hides the account. */
    private suspend fun <T> attempt(operation: CognitoOperation, codeSent: T? = null, block: suspend () -> T): AuthResult<T> = try {
        AuthResult.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: CognitoUnreachableException) {
        AuthResult.Failure(AuthError.Network)
    } catch (e: CognitoException) {
        if (codeSent != null && meansCodeSent(operation, e.code)) {
            AuthResult.Success(codeSent)
        } else {
            val error = authErrorOf(operation, e.code, e.serviceMessage)
            if (error == AuthError.Unexpected) logUnexpected(e.code)
            AuthResult.Failure(error)
        }
    } catch (e: Exception) {
        logUnexpected(e::class.simpleName ?: "Exception")
        AuthResult.Failure(AuthError.Unexpected)
    }

    /** Logs the error code only: never an email, password, code or token (DES-001 §3.1 "Auth errors", SPEC-001/NFR-8). */
    private fun logUnexpected(code: String) {
        log("Cognito client: unexpected error " + code.filter { it.isLetterOrDigit() || it == ' ' }.take(64))
    }
}
