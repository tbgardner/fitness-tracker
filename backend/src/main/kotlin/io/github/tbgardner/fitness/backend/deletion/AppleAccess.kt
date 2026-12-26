package io.github.tbgardner.fitness.backend.deletion

import io.github.tbgardner.fitness.backend.federation.StoredAppleTokens
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient

/**
 * Ends Fiare's access in the Apple account (ARCH-004 D-6, CP-004/US-6.AC-3): asks Apple to revoke [refreshToken], the one the
 * inbound federation trigger kept for [appleUserId]. True only when Apple answered 200 (*removed*). A missing token (null) or any
 * error is false (*not removed*); an implementation never throws.
 */
fun interface AppleAccessRevoker {
    fun revoke(appleUserId: String, refreshToken: String?): Boolean
}

/** AP-6: Apple's user id in the account's `identities`, or null for an account that is not an Apple account. */
fun interface AppleIdentities {
    fun appleUserId(username: String): String?
}

/**
 * The part of requestAccountDeletion that ends Apple's access (ARCH-004 D-6): finds Apple's id of the account (AP-6), reads the
 * stored token, asks the [revoker] and deletes the token item in both cases. Nothing here stops the deletion: any failure is *not
 * removed* (CP-004/US-6.AC-5). The log names the case only: never a token, a user id or an email (CP-004/NFR-2).
 */
class AppleAccessEnding(
    private val identities: AppleIdentities,
    private val tokens: StoredAppleTokens,
    private val revoker: AppleAccessRevoker,
    private val log: (String) -> Unit = ::println,
) {
    /** True for an account that is not an Apple account, or whose access Apple ended; false otherwise. */
    fun end(username: String): Boolean {
        val appleUserId = try {
            identities.appleUserId(username)
        } catch (e: Exception) {
            log("apple-access: not-removed (identities ${e.javaClass.simpleName})")
            return false
        } ?: return true
        val token = try {
            tokens.get(appleUserId)
        } catch (e: Exception) {
            log("apple-access: token-read-error ${e.javaClass.simpleName}")
            null
        }
        val removed = try {
            token != null && revoker.revoke(appleUserId, token)
        } catch (e: Exception) {
            log("apple-access: revoke-error ${e.javaClass.simpleName}")
            false
        }
        try {
            tokens.delete(appleUserId)
        } catch (e: Exception) {
            log("apple-access: token-delete-error ${e.javaClass.simpleName}")
        }
        log(
            if (removed) {
                "apple-access: removed"
            } else if (token ==
                null
            ) {
                "apple-access: not-removed (no token)"
            } else {
                "apple-access: not-removed"
            },
        )
        return removed
    }

    companion object {
        /** For a function with no Apple sign-in at all (the acceptance stand-in): every account is not an Apple account. */
        val NONE = AppleAccessEnding(
            { null },
            object : StoredAppleTokens {
                override fun get(appleUserId: String): String? = null

                override fun delete(appleUserId: String) = Unit
            },
            { _, _ -> false },
        )
    }
}

/** The providers whose users hold an Apple id: Sign in with Apple, and the dev stand-in's `TestApple` (ARCH-004 D-8). */
private val APPLE_PROVIDERS = setOf("signinwithapple", "testapple")

/**
 * AP-6: Cognito AdminGetUser, the `identities` attribute (a JSON array of `{userId, providerName, ...}`). The API function has
 * `AdminGetUser` on its pool already.
 */
class CognitoAppleIdentities(private val client: CognitoIdentityProviderClient, private val userPoolId: String) : AppleIdentities {
    override fun appleUserId(username: String): String? {
        val user = client.adminGetUser { it.userPoolId(userPoolId).username(username) }
        val identities = user.userAttributes().firstOrNull { it.name() == "identities" }?.value() ?: return null
        return appleUserIdOf(identities)
    }
}

/** The Apple user id in the text of an `identities` attribute, or null. */
internal fun appleUserIdOf(identities: String): String? = (Json.parseToJsonElement(identities) as? JsonArray)
    ?.mapNotNull { it as? JsonObject }
    ?.firstOrNull { it["providerName"]?.jsonPrimitive?.content?.lowercase() in APPLE_PROVIDERS }
    ?.get("userId")?.jsonPrimitive?.content
    ?.takeIf { it.isNotBlank() }
