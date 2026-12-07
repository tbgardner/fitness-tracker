package io.github.tbgardner.fitness.shared.auth

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The client's operations, session state and token handling (DES-001 §3.1), with Cognito faked. */
class CognitoClientTest {
    private val signedIn = SessionState.SignedIn(USER_ID, EMAIL)

    private fun storedTokens(accessToken: String) = StoredTokens(accessToken, ID_TOKEN, "refresh-1", USER_ID, EMAIL)

    private suspend fun storage(accessToken: String = accessTokenExpiring(3600)) =
        InMemoryTokenStorage().apply { write(storedTokens(accessToken)) }

    private fun Request.value(name: String) = body.string(name)

    private fun Request.nested(parent: String, name: String) = body.getValue(parent).jsonObject.string(name)

    @Test
    fun signUpSendsTheEmailAndThePrivacyNoticeVersion() = runTest {
        val cognito = FakeCognito()
        assertEquals(AuthResult.Success(AuthSuccess.PendingVerification), cognito.client().signUp(EMAIL, PASSWORD, "2026-11-01"))
        val request = cognito.requests.single()
        assertEquals("SignUp", request.action)
        assertEquals("example-client", request.value("ClientId"))
        assertEquals(EMAIL, request.value("Username"))
        assertTrue(""""Name":"custom:privacy_version","Value":"2026-11-01"""" in request.text)
    }

    /** NFR-2: the tokens go to the token storage only; the password is never sent at sign-in (D-11). */
    @Test
    fun signInUsesSrpAndStoresTheTokens() = runTest {
        val cognito = FakeCognito()
        val storage = InMemoryTokenStorage()
        val client = cognito.client(storage)

        assertEquals(AuthResult.Success(AuthSuccess.SignedIn), client.signIn(EMAIL, PASSWORD))

        assertEquals(listOf("InitiateAuth", "RespondToAuthChallenge"), cognito.actions)
        val (initiate, respond) = cognito.requests
        assertEquals("USER_SRP_AUTH", initiate.value("AuthFlow"))
        assertEquals(USER_ID, respond.nested("ChallengeResponses", "USERNAME"))
        assertEquals("c2VjcmV0", respond.nested("ChallengeResponses", "PASSWORD_CLAIM_SECRET_BLOCK"))
        assertEquals("Sun Dec 6 09:00:00 UTC 2026", respond.nested("ChallengeResponses", "TIMESTAMP"))
        assertTrue(cognito.requests.none { PASSWORD in it.text })
        assertEquals(storedTokens(accessTokenExpiring(3600)), storage.read())
        assertEquals(signedIn, client.session.value)
        assertTrue(cognito.logged.isEmpty())
    }

    @Test
    fun aFailedSignInStoresNothing() = runTest {
        val cognito =
            FakeCognito {
                if (it.action == "InitiateAuth") Answer.Ok(CHALLENGE) else Answer.Error("NotAuthorizedException", "Incorrect")
            }
        val storage = InMemoryTokenStorage()
        val client = cognito.client(storage)
        assertEquals(AuthResult.Failure(AuthError.InvalidCredentials), client.signIn(EMAIL, PASSWORD))
        assertNull(storage.read())
        assertEquals(SessionState.SignedOut, client.session.value)
    }

    @Test
    fun confirmSignUpNeverSignsIn() = runTest {
        val cognito = FakeCognito()
        val client = cognito.client()
        assertEquals(AuthResult.Success(AuthSuccess.Verified), client.confirmSignUp(EMAIL, "123456"))
        assertEquals(listOf("ConfirmSignUp"), cognito.actions)
        assertEquals(SessionState.SignedOut, client.session.value)
    }

    @Test
    fun confirmSignUpAndSignInConfirmsThenSignsIn() = runTest {
        val cognito = FakeCognito()
        val client = cognito.client()
        assertEquals(AuthResult.Success(AuthSuccess.SignedIn), client.confirmSignUpAndSignIn(EMAIL, "123456", PASSWORD))
        assertEquals(listOf("ConfirmSignUp", "InitiateAuth", "RespondToAuthChallenge"), cognito.actions)
        assertEquals(signedIn, client.session.value)
    }

    @Test
    fun aFailedSignInStepAfterTheConfirmationGivesVerified() = runTest {
        val failures =
            listOf(
                Answer.Error("NotAuthorizedException", "Password attempts exceeded"),
                Answer.Error("TooManyRequestsException"),
                Answer.Error("UserNotConfirmedException"),
                Answer.Unreachable,
            )
        for (failure in failures) {
            val client = FakeCognito { if (it.action == "ConfirmSignUp") Answer.Ok() else failure }.client()
            assertEquals(AuthResult.Success(AuthSuccess.Verified), client.confirmSignUpAndSignIn(EMAIL, "123456", PASSWORD))
            assertEquals(SessionState.SignedOut, client.session.value)
        }
    }

    @Test
    fun aStoredRefreshTokenMeansSignedInAtStartUp() = runTest {
        val cognito = FakeCognito()
        assertEquals(signedIn, cognito.client(storage()).session.value)
        assertEquals(SessionState.SignedOut, cognito.client().session.value)
        assertTrue(cognito.requests.isEmpty())
    }

    /** NFR-2: sign-out revokes the refresh token and deletes the stored tokens (US-2.AC-3). */
    @Test
    fun signOutRevokesTheRefreshTokenAndDeletesTheTokens() = runTest {
        val cognito = FakeCognito()
        val storage = storage()
        val client = cognito.client(storage)

        assertEquals(AuthResult.Success(AuthSuccess.SignedOut), client.signOut())

        val revoke = cognito.requests.single()
        assertEquals("RevokeToken", revoke.action)
        assertEquals("refresh-1", revoke.value("Token"))
        assertEquals("example-client", revoke.value("ClientId"))
        assertNull(storage.read())
        assertEquals(SessionState.SignedOut, client.session.value)
    }

    @Test
    fun signOutSucceedsWhenRevocationFails() = runTest {
        for (failure in listOf(Answer.Unreachable, Answer.Error("InternalErrorException"))) {
            val storage = storage()
            val client = FakeCognito { failure }.client(storage)
            assertEquals(AuthResult.Success(AuthSuccess.SignedOut), client.signOut())
            assertNull(storage.read())
            assertEquals(SessionState.SignedOut, client.session.value)
        }
    }

    /** A storage that can't delete, and with [writable] false can't be written either. */
    private class StuckStorage(private val kept: InMemoryTokenStorage, val writable: Boolean) : TokenStorage by kept {
        override suspend fun write(tokens: StoredTokens) {
            check(writable) { "cannot write" }
            kept.write(tokens)
        }

        override suspend fun clear(): Unit = error("cannot delete")
    }

    /** US-2.AC-3: a later start-up must not bring back a session the user ended. */
    @Test
    fun tokensThatCannotBeDeletedAreOverwritten() = runTest {
        val cognito = FakeCognito { Answer.Unreachable }
        val storage = StuckStorage(storage(), writable = true)

        assertEquals(AuthResult.Success(AuthSuccess.SignedOut), cognito.client(storage).signOut())

        assertEquals("", storage.read()?.refreshToken)
        val restarted = cognito.client(storage)
        assertEquals(SessionState.SignedOut, restarted.session.value)
        assertEquals(AuthResult.Failure(AuthError.SessionExpired), restarted.accessToken())
        assertEquals(listOf("RevokeToken"), cognito.actions)
    }

    @Test
    fun signOutFailsWhenTheTokensCanNeitherBeDeletedNorOverwritten() = runTest {
        val client = FakeCognito().client(StuckStorage(storage(), writable = false))
        assertEquals(AuthResult.Failure(AuthError.Unexpected), client.signOut())
        assertEquals(SessionState.SignedOut, client.session.value)
    }

    @Test
    fun aTokenValidForMoreThanAMinuteIsReturnedAsItIs() = runTest {
        val cognito = FakeCognito()
        val token = accessTokenExpiring(61)
        assertEquals(AuthResult.Success(AccessToken(token)), cognito.client(storage(token)).accessToken())
        assertTrue(cognito.requests.isEmpty())
    }

    @Test
    fun anExpiredOrExpiringTokenIsRefreshedFirst() = runTest {
        for (old in listOf(accessTokenExpiring(60), accessTokenExpiring(-5), "")) {
            val fresh = accessTokenExpiring(3600)
            val cognito = FakeCognito { Answer.Ok(authenticationResult(fresh, refreshToken = null)) }
            val storage = storage(old)
            assertEquals(AuthResult.Success(AccessToken(fresh)), cognito.client(storage).accessToken())
            val refresh = cognito.requests.single()
            assertEquals("REFRESH_TOKEN_AUTH", refresh.value("AuthFlow"))
            assertEquals("refresh-1", refresh.nested("AuthParameters", "REFRESH_TOKEN"))
            assertEquals(storedTokens(fresh), storage.read())
        }
    }

    @Test
    fun aRejectedRefreshEndsTheSession() = runTest {
        for (code in listOf("NotAuthorizedException", "UserNotFoundException")) {
            val storage = storage("")
            val client = FakeCognito { Answer.Error(code, "Refresh Token has been revoked") }.client(storage)
            assertEquals(AuthResult.Failure(AuthError.SessionExpired), client.accessToken())
            assertNull(storage.read())
            assertEquals(SessionState.SignedOut, client.session.value)
        }
    }

    @Test
    fun aRefreshThatCannotBeMadeKeepsTheSession() = runTest {
        val cases =
            mapOf(
                Answer.Unreachable to AuthError.Network,
                Answer.Error("TooManyRequestsException") to AuthError.TooManyAttempts,
                Answer.Error("InternalErrorException") to AuthError.Unexpected,
            )
        for ((answer, error) in cases) {
            val storage = storage("")
            val client = FakeCognito { answer }.client(storage)
            assertEquals(AuthResult.Failure(error), client.accessToken())
            assertEquals(storedTokens(""), storage.read())
            assertEquals(signedIn, client.session.value)
        }
    }

    @Test
    fun thereIsNoAccessTokenWhenNobodyIsSignedIn() = runTest {
        val cognito = FakeCognito()
        assertEquals(AuthResult.Failure(AuthError.SessionExpired), cognito.client().accessToken())
        assertTrue(cognito.requests.isEmpty())
    }

    @Test
    fun theSecureValueHoldsTheTokensUntilCleared() = runTest {
        var kept: ByteArray? = null
        val value =
            object : SecureValue {
                override fun read() = kept

                override fun write(value: ByteArray) {
                    kept = value
                }

                override fun delete() {
                    kept = null
                }
            }
        val storage = EncryptedTokenStorage(value)
        assertNull(storage.read())
        storage.write(storedTokens("access"))
        assertEquals(storedTokens("access"), EncryptedTokenStorage(value).read())
        storage.clear()
        assertNull(kept)
        kept = "not json".encodeToByteArray()
        assertNull(storage.read())
        assertFalse("refresh-1" in storedTokens("access").toString())
    }
}
