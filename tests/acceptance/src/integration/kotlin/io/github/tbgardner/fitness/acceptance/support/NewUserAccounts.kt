package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.backend.api.ApiRequest
import io.github.tbgardner.fitness.backend.api.Caller
import io.github.tbgardner.fitness.backend.deletion.AppleAccessEnding
import io.github.tbgardner.fitness.backend.deletion.CognitoAccountAdmin
import io.github.tbgardner.fitness.backend.deletion.CognitoAppleIdentities
import io.github.tbgardner.fitness.backend.deletion.DeleteAccount
import io.github.tbgardner.fitness.backend.deletion.DynamoDbUserData
import io.github.tbgardner.fitness.backend.deletion.RequestAccountDeletion
import io.github.tbgardner.fitness.backend.federation.StoredAppleTokens
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.SignInProvider
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.AssumptionViolatedException
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.fail
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** The environment variable with which the `dev-destructive` job lets the new-user cases run. */
const val DEV_DESTRUCTIVE = "ACCEPTANCE_DEV_DESTRUCTIVE"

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

    /**
     * Units a run of one case can add: one for the first sign-in of the month and one for the deletion (ARCH-004 D-8). A leftover of
     * the last run is removed through the deployed deletion, so that the deletion function records its `DELETED#` unit (AP-7); that
     * adds up to two more (the deletion, and the sign-in if it is the month's first for the id).
     */
    private fun unitsNeeded(): Int = 2 + if (ProviderAccounts.read(userName) != null) 2 else 0

    /**
     * Skips the test outside the `dev-destructive` job, which sets [DEV_DESTRUCTIVE] to `true`: each run bills new users, and the
     * post-deployment run may add none (ARCH-004 D-8, §11.2; TST-004 paid_services). Also skips it when fewer units
     * are left under the stand-in's cap than the case needs (the job reads the count before it starts).
     */
    fun requireRoom() {
        if (System.getenv(DEV_DESTRUCTIVE) != "true") {
            throw AssumptionViolatedException("a new-user case runs only in the dev-destructive job ($DEV_DESTRUCTIVE=true)")
        }
        val left = StandInUsage.unitsLeft()
        val needed = unitsNeeded()
        if (left < needed) {
            throw AssumptionViolatedException(
                "the stand-in's monthly cap is nearly reached ($left units left, $needed needed): no new-user case runs",
            )
        }
    }

    /**
     * Begins the run by deleting what the last one left (ARCH-004 D-8): signs in to the existing id (the same user, so no new billed
     * user) and sends DELETE to the deployed requestAccountDeletion, so the deletion function records its unit of the stand-in's count
     * and removes the user, its data and Apple's token item. Never AdminDeleteUser, which would leave the count below what Cognito bills.
     */
    suspend fun removeLeftover() {
        val user = ProviderAccounts.read(userName) ?: return
        val app = ProviderApp()
        assertIs<AuthResult.Success<*>>(app.signIn(provider, standIn), "given: the leftover user signs in")
        assertEquals(
            202,
            app.raw(
                "POST",
                "/profile/deletion",
                buildJsonObject {
                    put("confirmation", "DELETE")
                }.toString(),
            ).status,
            "given: the leftover is deleted",
        )
        awaitDeleted(this, user.sub)
    }
}

/** What the deletion handler answered: the status and the `appleAccessRemoved` field of the 202 body (never the rest of a body). */
data class DeletionAnswer(val status: Int, val appleAccessRemoved: Boolean?)

/**
 * requestAccountDeletion (ARCH-004 D-5, D-6), run as the backend handler in the test JVM against the dev pool and table, with a
 * [FakeAppleAccessRevoker] in the place of the real one (TST-004 strategy: integration), so no call reaches Apple. The test role has
 * the actions of ARCH-004 §9 only: no AdminDisableUser and no GetItem. So the account is not disabled first, the deletion function's
 * work (`DeleteAccount`) runs in this JVM in place of the asynchronous function, and Apple's token item is read with a Query.
 * [typed] is the confirmation text; [accessToken] is the user's token, from which the caller is read as the router does.
 */
object AccountDeletionHandler {
    @Suppress("RedundantSuspendModifier")
    suspend fun request(accessToken: String, typed: String, revoker: FakeAppleAccessRevoker): DeletionAnswer {
        val claims = Json.parseToJsonElement(String(Base64.getUrlDecoder().decode(accessToken.split('.')[1]))).jsonObject
        val caller = Caller(claims.getValue("sub").jsonPrimitive.content, claims.getValue("username").jsonPrimitive.content)
        val table = DevStack.DATA_TABLE_NAME
        val userPoolId = DevStack.USER_POOL_ID
        val request = RequestAccountDeletion(
            disabler = {},
            starter = {
                DeleteAccount(DynamoDbUserData(DevPool.dynamoDb, table), CognitoAccountAdmin(DevPool.cognito, userPoolId))(it)
            },
            apple = AppleAccessEnding(
                identities = CognitoAppleIdentities(DevPool.cognito, userPoolId),
                tokens = QueriedAppleTokens(table),
                revoker = { appleUserId, refreshToken -> revoker.revoke(appleUserId, refreshToken) },
            ),
        )
        val body = buildJsonObject { put("confirmation", typed) }.toString()
        val response = request.operation().handle(ApiRequest(caller, body))
        val removed = runCatching { Json.parseToJsonElement(response.body).jsonObject["appleAccessRemoved"]?.jsonPrimitive?.booleanOrNull }
        return DeletionAnswer(response.status, removed.getOrNull())
    }

    /** Apple's token items as the test role may reach them: Query to read, DeleteItem to delete (§9 has no GetItem for it). */
    private class QueriedAppleTokens(private val table: String) : StoredAppleTokens {
        override fun get(appleUserId: String): String? =
            ProviderAccounts.appleTokenItems(appleUserId).firstOrNull()?.get("refreshToken")?.s()

        override fun delete(appleUserId: String) {
            DevPool.dynamoDb.deleteItem {
                it.tableName(table).key(
                    mapOf("PK" to AttributeValue.fromS("APPLETOKEN#$appleUserId"), "SK" to AttributeValue.fromS("TOKEN")),
                )
            }
        }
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
