package io.github.tbgardner.fitness.backend.deletion

import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.RequestStreamHandler
import io.github.tbgardner.fitness.backend.api.ENV_TABLE_NAME
import io.github.tbgardner.fitness.backend.api.ENV_USER_POOL_ID
import io.github.tbgardner.fitness.backend.api.requestLogLine
import io.github.tbgardner.fitness.backend.federation.DynamoDbAppleTokens
import io.github.tbgardner.fitness.backend.testprovider.DynamoDbUsageStore
import io.github.tbgardner.fitness.backend.testprovider.MonthlyUsage
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant

private const val OPERATION = "deleteAccount"

/**
 * Lambda entry point of the account-deletion function (COMP-6, DES-001 D-4, AP-8):
 * `io.github.tbgardner.fitness.backend.deletion.AccountDeletionHandler::handleRequest`. It is invoked asynchronously, so a run
 * that fails is thrown for Lambda to repeat. One structured line per run, with the request id and the user id (§8 NFR-8). What is
 * thrown carries no message or cause, because the runtime logs them and they can quote request data.
 */
class AccountDeletionHandler(private val deleteAccount: DeleteAccount) : RequestStreamHandler {
    constructor() : this(productionDeleteAccount())

    override fun handleRequest(input: InputStream, output: OutputStream, context: Context) {
        var userId: String? = null
        try {
            val deletion = AccountDeletion.fromEvent(input.readBytes().decodeToString())
            userId = deletion.userId
            deleteAccount(deletion)
        } catch (e: Exception) {
            context.logger.log(requestLogLine(context.awsRequestId, userId, OPERATION, 500, e) + "\n")
            throw IllegalStateException("account deletion failed")
        }
        context.logger.log(requestLogLine(context.awsRequestId, userId, OPERATION, 200) + "\n")
    }
}

/**
 * Set to `true` by the dev stack only (ARCH-004 AP-7, D-8): the deletion function then counts the deletion of a stand-in user. The
 * prod stack has neither the variable nor the grant.
 */
const val ENV_COUNT_TEST_PROVIDER_DELETIONS = "COUNT_TEST_PROVIDER_DELETIONS"

private fun productionDeleteAccount(): DeleteAccount {
    val dynamoDb = DynamoDbClient.create()
    val tableName = requireEnv(ENV_TABLE_NAME)
    val counts = System.getenv(ENV_COUNT_TEST_PROVIDER_DELETIONS) == "true"
    val cognito = CognitoIdentityProviderClient.create()
    val userPoolId = requireEnv(ENV_USER_POOL_ID)
    val identities = CognitoAppleIdentities(cognito, userPoolId)
    return DeleteAccount(
        DynamoDbUserData(dynamoDb, tableName),
        if (counts) TestProviderDeletions(MonthlyUsage(DynamoDbUsageStore(dynamoDb, tableName))) else null,
        AppleTokenRemover(DynamoDbAppleTokens(dynamoDb, tableName)::delete),
        // An account that is gone (a repeated run) has no identities to read: skip the step.
        AppleIdentities {
            try {
                identities.appleUserId(it)
            } catch (e: UserNotFoundException) {
                null
            }
        },
        CognitoAccountAdmin(cognito, userPoolId),
    )
}

/** AP-7: a user of the stand-in's providers (`TestApple_…`, `TestGoogle_…`, matched ignoring case as the pool does) is one more unit. */
class TestProviderDeletions(private val usage: MonthlyUsage, private val now: () -> Instant = Instant::now) : DeletionUsageRecorder {
    override fun record(deletion: AccountDeletion) {
        if (STAND_IN_PREFIXES.none { deletion.username.startsWith(it, ignoreCase = true) }) return
        usage.recordDeletion(deletion.username, deletion.userId, now())
    }

    private companion object {
        val STAND_IN_PREFIXES = listOf("TestApple_", "TestGoogle_")
    }
}

private fun requireEnv(name: String): String = checkNotNull(System.getenv(name)) { "environment variable $name is not set" }
