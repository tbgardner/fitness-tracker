package io.github.tbgardner.fitness.backend.profile

import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException
import kotlin.time.toKotlinInstant

/** The custom attribute with the accepted privacy-notice version (DES-001 D-7). */
private const val PRIVACY_NOTICE_ATTRIBUTE = "custom:privacy_version"

/**
 * Reads an account with `AdminGetUser`: the access token carries neither the email nor the privacy-notice version, and the
 * account's creation date is not one of its attributes.
 * Also sets the privacy-notice version with `AdminUpdateUserAttributes` (ARCH-004 D-4, AP-2).
 */
class CognitoAccountDirectory(private val client: CognitoIdentityProviderClient, private val userPoolId: String) :
    AccountDirectory,
    PrivacyVersionRecorder {
    override fun record(username: String, version: String) {
        client.adminUpdateUserAttributes {
            it.userPoolId(
                userPoolId,
            ).username(username).userAttributes(AttributeType.builder().name(PRIVACY_NOTICE_ATTRIBUTE).value(version).build())
        }
    }

    override fun find(username: String): Account? {
        val user =
            try {
                client.adminGetUser { it.userPoolId(userPoolId).username(username) }
            } catch (e: UserNotFoundException) {
                return null
            }
        val attributes = user.userAttributes().associate { it.name() to it.value() }
        return Account(user.enabled(), attributes["email"], attributes[PRIVACY_NOTICE_ATTRIBUTE], user.userCreateDate().toKotlinInstant())
    }
}
