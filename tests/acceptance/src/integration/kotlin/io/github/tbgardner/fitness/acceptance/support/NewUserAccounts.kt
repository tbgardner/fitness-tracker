package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.shared.auth.SignInProvider
import kotlinx.coroutines.delay
import org.junit.AssumptionViolatedException
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import kotlin.test.fail
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * The stand-in account ids of the cases that need a truly new user, run only in the `dev-destructive` job (ARCH-004 D-8, TST-004
 * test_data: six ids in all, each reused every run). This task uses three: apple-delete (TC-6.3.2), apple-refused (TC-6.5.1) and
 * hidden-delete (TC-7.2.1, hidden form `<id>@privaterelay.example.com`). The emails are tagged `user+newuser-<key>@example.com`; none
 * equals the email of a fixed account (D-3(c)), so a sign-in never joins a fixed account and a deletion never removes one.
 */
enum class NewUserAccount(val provider: SignInProvider, val key: String, private val hideEmail: Boolean = false) {
    APPLE_DELETE(SignInProvider.Apple, "apple-delete"),
    APPLE_REFUSED(SignInProvider.Apple, "apple-refused"),
    HIDDEN_DELETE(SignInProvider.Apple, "hidden-delete", hideEmail = true),
    ;

    val email: String = "user+newuser-$key@example.com"

    /** What a tester types on the stand-in's page; a hidden email makes the page return `<id>@privaterelay.example.com`. */
    val standIn: StandInAccount = StandInAccount(email.substringBefore('@').replace('+', '.'), email, true, hideEmail)

    /** The user name Cognito makes for it, for AdminGetUser. */
    val userName: String get() = STAND_IN_USER_NAME_PREFIX.getValue(provider) + standIn.accountId

    /** One unit for the first sign-in of the month and one for the deletion (ARCH-004 D-8). */
    private val unitsNeeded = 2

    /** Skips the test when fewer units are left under the stand-in's cap than the case needs (the job reads the count before it starts). */
    fun requireRoom() {
        val left = StandInUsage.unitsLeft()
        if (left < unitsNeeded) {
            throw AssumptionViolatedException("the stand-in's monthly cap is nearly reached ($left units left): no new-user case runs")
        }
    }

    /**
     * Begins the run by deleting what the last one left (ARCH-004 D-8): the pool user, its data and profile. The test role may not
     * delete Apple's token item; the next sign-in's federation trigger replaces it.
     */
    fun removeLeftover() {
        val user = ProviderAccounts.read(userName) ?: return
        FixedAccounts.clearData(user.sub)
        DevPool.dynamoDb.deleteItem {
            it.tableName(io.github.tbgardner.fitness.acceptance.DevStack.DATA_TABLE_NAME)
                .key(mapOf("PK" to AttributeValue.fromS("USER#${user.sub}"), "SK" to AttributeValue.fromS("PROFILE")))
        }
        try {
            DevPool.cognito.adminDeleteUser { it.userPoolId(DevPool.cognitoConfig.userPoolId).username(userName) }
        } catch (_: UserNotFoundException) {
            // Already gone.
        }
    }
}

/** What the deletion handler answered: the status and the `appleAccessRemoved` field of the 202 body (never the rest of a body). */
data class DeletionAnswer(val status: Int, val appleAccessRemoved: Boolean?)

/**
 * requestAccountDeletion (ARCH-004 D-5, D-6), run as the backend handler in the test JVM against the dev pool and table, with a
 * [FakeAppleAccessRevoker] in the place of the real one (TST-004 strategy: integration). The acceptance classpath has no COMP-6 code
 * and the handler does not take a revoker yet, so this fails with "not implemented" until the task that builds it connects it.
 * [typed] is the confirmation text; [accessToken] is the user's token.
 */
object AccountDeletionHandler {
    @Suppress("UNUSED_PARAMETER")
    suspend fun request(accessToken: String, typed: String, revoker: FakeAppleAccessRevoker): DeletionAnswer {
        fail("not implemented: the deletion handler with an AppleAccessRevoker (ARCH-004 D-6) is not on the acceptance test classpath")
    }
}

/** Waits for the asynchronous deletion function (ARCH-004 D-5: "completes asynchronously") to remove [user]'s account and profile. */
suspend fun awaitDeleted(account: NewUserAccount, sub: String) {
    val start = TimeSource.Monotonic.markNow()
    while (ProviderAccounts.read(account.userName) != null || ProviderAccounts.profileItem(sub) != null) {
        if (start.elapsedNow() > 2.minutes) fail("the account and its profile are still there two minutes after the deletion")
        delay(2.seconds)
    }
}
