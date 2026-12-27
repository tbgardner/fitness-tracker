package io.github.tbgardner.fitness.backend.presignup

import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import software.amazon.awssdk.services.cognitoidentityprovider.model.ProviderUserIdentifierType
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException

/** An account of the pool with an email, as ListUsers gives it. */
data class PoolAccount(val userName: String, val enabled: Boolean, val status: String, val emailVerified: String?)

/** The pool calls the trigger needs (ARCH-004 D-3 case 2, AP-3, AP-4): the trigger's role may make only these, on its stack's pool. */
interface PoolAccounts {
    /** AP-3: the accounts with [email], at most 10. */
    fun findByEmail(email: String): List<PoolAccount>

    /** AP-4: links the provider user [sourceProvider]/[sourceId], which does not exist yet, to [destination]. */
    fun link(destination: PoolAccount, destinationProvider: Provider?, destinationId: String?, sourceProvider: Provider, sourceId: String)

    /** Deletes an account. One that is gone already is not an error. */
    fun delete(userName: String)
}

private const val MAX_RESULTS = 10
private const val COGNITO_SUBJECT = "Cognito_Subject"

/**
 * The pools' accounts, by pool id, all with one client. [createClient] is called here and not at the first pool call, so the caller
 * decides when the client is built (FLC-084).
 */
internal fun poolAccountsWith(createClient: () -> CognitoIdentityProviderClient): (userPoolId: String) -> PoolAccounts {
    val client = createClient()
    return { userPoolId -> CognitoPoolAccounts(client, userPoolId) }
}

class CognitoPoolAccounts(private val client: CognitoIdentityProviderClient, private val userPoolId: String) : PoolAccounts {
    override fun findByEmail(email: String): List<PoolAccount> {
        // The filter is `email = "<address>"`; a quote or backslash in the address must not end the string.
        val quoted = email.replace("\\", "\\\\").replace("\"", "\\\"")
        return client.listUsers { it.userPoolId(userPoolId).filter("email = \"$quoted\"").limit(MAX_RESULTS) }.users().map { user ->
            PoolAccount(
                userName = user.username(),
                enabled = user.enabled(),
                status = user.userStatusAsString(),
                emailVerified = user.attributes().firstOrNull { it.name() == "email_verified" }?.value(),
            )
        }
    }

    override fun link(
        destination: PoolAccount,
        destinationProvider: Provider?,
        destinationId: String?,
        sourceProvider: Provider,
        sourceId: String,
    ) {
        val destinationUser = if (destinationProvider == null) {
            ProviderUserIdentifierType.builder().providerName("Cognito").providerAttributeValue(destination.userName).build()
        } else {
            ProviderUserIdentifierType.builder().providerName(destinationProvider.name).providerAttributeName(COGNITO_SUBJECT)
                .providerAttributeValue(destinationId).build()
        }
        val sourceUser = ProviderUserIdentifierType.builder().providerName(sourceProvider.name).providerAttributeName(COGNITO_SUBJECT)
            .providerAttributeValue(sourceId).build()
        client.adminLinkProviderForUser { it.userPoolId(userPoolId).destinationUser(destinationUser).sourceUser(sourceUser) }
    }

    override fun delete(userName: String) {
        try {
            client.adminDeleteUser { it.userPoolId(userPoolId).username(userName) }
        } catch (_: UserNotFoundException) {
            // Gone already.
        }
    }
}
