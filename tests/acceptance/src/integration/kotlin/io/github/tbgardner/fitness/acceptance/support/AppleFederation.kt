package io.github.tbgardner.fitness.acceptance.support

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

/** What a [FakeAppleAccessRevoker] answers (ARCH-004 D-6): Apple's 200 is *removed*; a missing token or any error is *not removed*. */
enum class RevokeOutcome { REMOVED, NOT_REMOVED }

/**
 * A fake of the AppleAccessRevoker of ARCH-004 D-6 (TST-004 strategy: integration). The cases that need Apple's side (TC-6.3.2 with a
 * revoker that succeeds, TC-6.5.1 with one that fails, TC-7.2.1) run the backend handler in the test JVM against the dev pool and
 * table with this fake in the place of the real revoker, so no call reaches Apple.
 *
 * COMP-6 does not have the `AppleAccessRevoker` interface yet (a later task of PLAN-004 adds it). When it does, the test that runs the
 * handler passes `fake::revoke` through the interface's one method; this class keeps what the case asserts on: [revoked], the Apple
 * user ids and tokens it was asked to revoke. It never prints a token.
 */
class FakeAppleAccessRevoker(val outcome: RevokeOutcome) {
    /** One call: the Apple user id the revoker was asked for and whether it was given a stored refresh token. */
    data class Call(val appleUserId: String, val hadToken: Boolean)

    private val recorded = CopyOnWriteArrayList<Call>()

    /** The calls so far, in order. */
    val revoked: List<Call> get() = recorded.toList()

    /** True when Apple would say 200 (*removed*). */
    fun revoke(appleUserId: String, refreshToken: String?): Boolean {
        recorded += Call(appleUserId, refreshToken != null)
        return outcome == RevokeOutcome.REMOVED && refreshToken != null
    }
}

/**
 * A synthetic event of Cognito's inbound federation trigger (ARCH-004 D-6, checked 2026-12-25: `triggerSource`
 * `InboundFederation_ExternalProvider`, the token response in `request.attributes.tokenResponse`, Apple's user id in `idToken.sub`),
 * for TC-1.5.2 and the cases that seed the token item (TC-6.3.2). The refresh token is made up, as the stand-in gives none
 * (TST-004 test_data). D-6 pins only `request.attributes.tokenResponse` and `idToken.sub`; `idToken` and `userInfo` sit inside
 * `request.attributes` as in Cognito's event. The first pinned test of ARCH-004 §13 confirms the shape, and the case task adjusts it.
 */
object AppleFederationEvents {
    /** A made-up refresh token that is different every call. Never printed. */
    fun madeUpRefreshToken(): String = "test-refresh-" + UUID.randomUUID()

    /**
     * The event of an Apple sign-in of [appleUserId] in [userPoolId]. [providerType] `SignInWithApple` is Apple's; another value
     * (`Google`, `OIDC`) is the event of another provider, for which the trigger does nothing.
     */
    fun event(
        userPoolId: String,
        appleUserId: String,
        refreshToken: String = madeUpRefreshToken(),
        email: String = "$appleUserId@example.com",
        providerType: String = "SignInWithApple",
        region: String = userPoolId.substringBefore('_'),
    ): JsonObject = buildJsonObject {
        put("version", JsonPrimitive("1"))
        put("triggerSource", JsonPrimitive("InboundFederation_ExternalProvider"))
        put("region", JsonPrimitive(region))
        put("userPoolId", JsonPrimitive(userPoolId))
        put("userName", JsonPrimitive("SignInWithApple_$appleUserId"))
        put(
            "callerContext",
            buildJsonObject {
                put("awsSdkVersion", JsonPrimitive("synthetic"))
                put("clientId", JsonPrimitive("synthetic"))
            },
        )
        put(
            "request",
            buildJsonObject {
                put(
                    "providerName",
                    JsonPrimitive(providerType),
                )
                put("providerType", JsonPrimitive(providerType))
                put(
                    "attributes",
                    buildJsonObject {
                        put(
                            "tokenResponse",
                            buildJsonObject {
                                put("refresh_token", JsonPrimitive(refreshToken))
                                put("token_type", JsonPrimitive("Bearer"))
                                put("expires_in", JsonPrimitive("3600"))
                            },
                        )
                        put("sub", JsonPrimitive(appleUserId))
                        put("email", JsonPrimitive(email))
                        put("email_verified", JsonPrimitive("true"))
                    },
                )
                put("idToken", buildJsonObject { put("sub", JsonPrimitive(appleUserId)) })
            },
        )
        put("response", buildJsonObject {})
    }
}
