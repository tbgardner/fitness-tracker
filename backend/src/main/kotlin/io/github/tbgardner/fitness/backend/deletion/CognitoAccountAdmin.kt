package io.github.tbgardner.fitness.backend.deletion

import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException

/**
 * The Cognito admin calls of account deletion on the stack's user pool (DES-001 §9): the API function may only disable an account
 * (`AdminDisableUser`), the deletion function only delete one (`AdminDeleteUser`).
 */
class CognitoAccountAdmin(private val client: CognitoIdentityProviderClient, private val userPoolId: String) :
    AccountDisabler,
    AccountRemover {
    override fun disable(username: String) {
        client.adminDisableUser { it.userPoolId(userPoolId).username(username) }
    }

    override fun delete(username: String) {
        try {
            client.adminDeleteUser { it.userPoolId(userPoolId).username(username) }
        } catch (e: UserNotFoundException) {
            // An earlier run of this deletion removed it.
        }
    }
}
