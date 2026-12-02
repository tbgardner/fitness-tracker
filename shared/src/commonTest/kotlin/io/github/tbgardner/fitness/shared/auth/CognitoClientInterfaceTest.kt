package io.github.tbgardner.fitness.shared.auth

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** PLAN-001/TASK-6: the interim Cognito client and the in-memory token storage. */
class CognitoClientInterfaceTest {
    private val config = CognitoConfig(region = "eu-central-1", userPoolId = "eu-central-1_example", appClientId = "example-client")
    private val failure = AuthResult.Failure(AuthError.Unexpected)

    @Test
    fun interimClientFailsEveryOperationAndStaysSignedOut() = runTest {
        val storage = InMemoryTokenStorage()
        val client = CognitoClient(config, storage)
        val email = "test.user@example.com"

        assertEquals(SessionState.SignedOut, client.session.value)
        assertEquals(failure, client.signUp(email, "Correct-Horse-1", "2026-11-01"))
        assertEquals(failure, client.confirmSignUpAndSignIn(email, "000000", "Correct-Horse-1"))
        assertEquals(failure, client.confirmSignUp(email, "000000"))
        assertEquals(failure, client.resendCode(email))
        assertEquals(failure, client.signIn(email, "Correct-Horse-1"))
        assertEquals(failure, client.signOut())
        assertEquals(failure, client.startPasswordReset(email))
        assertEquals(failure, client.confirmPasswordReset(email, "000000", "Correct-Horse-2"))
        assertEquals(failure, client.accessToken())
        assertEquals(SessionState.SignedOut, client.session.value)
        assertNull(storage.read())
    }

    @Test
    fun inMemoryTokenStorageWritesReadsAndClears() = runTest {
        val storage = InMemoryTokenStorage()
        val tokens = StoredTokens(accessToken = "access", idToken = "id", refreshToken = "refresh")

        assertNull(storage.read())
        storage.write(tokens)
        assertEquals(tokens, storage.read())
        storage.clear()
        assertNull(storage.read())
    }

    @Test
    fun tokensNeverShowInToString() {
        val tokens = StoredTokens(accessToken = "access-secret", idToken = "id-secret", refreshToken = "refresh-secret")
        assertFalse("secret" in tokens.toString())
        assertFalse("secret" in AccessToken("access-secret").toString())
        assertFalse("secret" in AuthResult.Success(AccessToken("access-secret")).toString())
    }
}
