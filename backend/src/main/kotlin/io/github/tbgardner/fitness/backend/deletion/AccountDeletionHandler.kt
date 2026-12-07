package io.github.tbgardner.fitness.backend.deletion

import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.RequestStreamHandler
import io.github.tbgardner.fitness.backend.api.ENV_TABLE_NAME
import io.github.tbgardner.fitness.backend.api.ENV_USER_POOL_ID
import io.github.tbgardner.fitness.backend.api.requestLogLine
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import java.io.InputStream
import java.io.OutputStream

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

private fun productionDeleteAccount(): DeleteAccount = DeleteAccount(
    data = DynamoDbUserData(DynamoDbClient.create(), requireEnv(ENV_TABLE_NAME)),
    accounts = CognitoAccountAdmin(CognitoIdentityProviderClient.create(), requireEnv(ENV_USER_POOL_ID)),
)

private fun requireEnv(name: String): String = checkNotNull(System.getenv(name)) { "environment variable $name is not set" }
