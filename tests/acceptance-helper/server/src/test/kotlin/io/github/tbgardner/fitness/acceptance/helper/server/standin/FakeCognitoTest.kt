package io.github.tbgardner.fitness.acceptance.helper.server.standin

import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import io.github.tbgardner.fitness.acceptance.helper.CodeKind
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The stand-in's Cognito answers what DES-001 §3.1 maps: sign-up, codes, and the tokens the API's authorizer checks. */
class FakeCognitoTest {
    private val state = StandInState()
    private val tokens = TokenIssuer()
    private val cognito = FakeCognito(state, tokens, STANDIN_POOL_NAME)
    private val email = "new.user+1@example.com"

    private fun signUp(withPrivacyVersion: Boolean = true): JsonObject = cognito.call(
        "SignUp",
        buildJsonObject {
            put("Username", email)
            put("Password", "Lift2026")
            put(
                "UserAttributes",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("Name", "email")
                            put("Value", email)
                        },
                    )
                    if (withPrivacyVersion) {
                        add(
                            buildJsonObject {
                                put("Name", "custom:privacy_version")
                                put("Value", "v1")
                            },
                        )
                    }
                },
            )
        },
    )

    private fun confirm(code: String) = cognito.call(
        "ConfirmSignUp",
        buildJsonObject {
            put("Username", email)
            put("ConfirmationCode", code)
        },
    )

    @Test
    fun `sign-up makes a pending account and stores a code`() {
        signUp()
        assertEquals(AccountStatus.PENDING, state.status(email))
        assertNotNull(state.newestCode(email, CodeKind.VERIFY))
    }

    @Test
    fun `a sign-up without the privacy notice version is refused`() {
        assertEquals("UserLambdaValidationException", assertFailsWith<CognitoError> { signUp(withPrivacyVersion = false) }.type)
        assertEquals(AccountStatus.NONE, state.status(email))
    }

    @Test
    fun `a taken email gives UsernameExistsException`() {
        signUp()
        assertEquals("UsernameExistsException", assertFailsWith<CognitoError> { signUp() }.type)
    }

    @Test
    fun `a wrong code is refused and the newest code verifies`() {
        signUp()
        val newest = state.newestCode(email, CodeKind.VERIFY)!!.code
        assertEquals(
            "CodeMismatchException",
            assertFailsWith<CognitoError> {
                confirm(
                    if (newest ==
                        "000000"
                    ) {
                        "000001"
                    } else {
                        "000000"
                    },
                )
            }.type,
        )
        confirm(newest)
        assertEquals(AccountStatus.VERIFIED, state.status(email))
        assertEquals("NotAuthorizedException", assertFailsWith<CognitoError> { confirm(newest) }.type)
    }

    @Test
    fun `a new code gets a newer stored instant`() {
        signUp()
        val first = state.newestCode(email, CodeKind.VERIFY)!!
        cognito.call("ResendConfirmationCode", buildJsonObject { put("Username", email) })
        val second = state.newestCode(email, CodeKind.VERIFY)!!
        assert(second.storedAt > first.storedAt) { "storedAt must grow" }
    }

    @Test
    fun `an admin delete removes the account`() {
        signUp()
        assertEquals(true, state.delete(email))
        assertEquals(AccountStatus.NONE, state.status(email))
        assertNull(state.newestCode("none@example.com", CodeKind.RESET))
    }

    @Test
    fun `the access token carries the claims the router reads and is refused when altered`() {
        signUp()
        confirm(state.newestCode(email, CodeKind.VERIFY)!!.code)
        val user = state.user(email)!!
        val access = tokens.authenticationResult(user, null).string("AccessToken")!!
        val claims = assertNotNull(tokens.verify(access))
        assertEquals("access", claims.string("token_use"))
        assertEquals(API_SCOPE, claims.string("scope"))
        assertEquals(user.userId, claims.string("sub"))
        assertNull(tokens.verify(access.dropLast(2) + "xx"))
    }
}
