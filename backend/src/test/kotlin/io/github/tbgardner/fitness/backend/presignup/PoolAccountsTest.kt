package io.github.tbgardner.fitness.backend.presignup

import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import kotlin.test.Test
import kotlin.test.assertEquals

class PoolAccountsTest {
    // FLC-084: a client built during the first sign-in used up the trigger's time limit.
    @Test
    fun theClientIsBuiltOnceBeforeAnyPoolIsAskedFor() {
        var built = 0
        val poolAccounts = poolAccountsWith {
            built++
            NoCallClient
        }
        assertEquals(1, built, "the client is built at once")
        poolAccounts("eu-central-1_One")
        poolAccounts("eu-central-1_Two")
        assertEquals(1, built, "one client serves every pool id")
    }

    /** Every operation of the SDK's interface throws by default. */
    private object NoCallClient : CognitoIdentityProviderClient {
        override fun serviceName() = "cognito-idp"

        override fun close() = Unit
    }
}
