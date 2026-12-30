package io.github.tbgardner.fitness.acceptance.helper.server

import io.github.tbgardner.fitness.acceptance.helper.HelperProtocol
import io.github.tbgardner.fitness.acceptance.helper.HelperRequest
import io.github.tbgardner.fitness.acceptance.helper.HelperResponse
import io.github.tbgardner.fitness.shared.auth.CognitoConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import kotlin.system.exitProcess

/** The dev code catcher's table (DES-001 §10). */
const val DEFAULT_CODE_TABLE = "fitness-test-codes-dev"

/** The dev data table (DES-001 §5.2), where resetUserData removes a fixed test account's data (FLC-046). */
const val DEFAULT_DATA_TABLE = "fitness-dev"

/**
 * Starts the helper. Environment: ACCEPTANCE_USER_POOL_ID (required), CODE_TABLE_NAME (default fitness-test-codes-dev),
 * DATA_TABLE_NAME (default fitness-dev, for resetUserData, FLC-046, and the provider resets, FLC-077), SIGN_UP_CAP (default 9000, FLC-047),
 * HELPER_PORT (default [HelperProtocol.DEFAULT_PORT]); AWS credentials (the test role) and AWS_REGION as the AWS SDK reads them.
 * ACCEPTANCE_APP_CLIENT_ID and ACCEPTANCE_API_URL (the mobile app client and the API address) turn on logWorkout (FLC-004) and setRestSettings (PLAN-006/TASK-8);
 * ACCEPTANCE_APP_CLIENT_ID alone turns on prepareFixedAccount (FLC-046).
 * Prints one line when it listens and, for a failed request, only the error's class: never an email address, a code or a token.
 */
fun main() {
    val userPoolId = System.getenv("ACCEPTANCE_USER_POOL_ID").orEmpty()
    if (userPoolId.isBlank()) {
        System.err.println("ACCEPTANCE_USER_POOL_ID is not set")
        exitProcess(2)
    }
    val tableName = System.getenv("CODE_TABLE_NAME")?.takeIf { it.isNotBlank() } ?: DEFAULT_CODE_TABLE
    val port = System.getenv("HELPER_PORT")?.toIntOrNull() ?: HelperProtocol.DEFAULT_PORT
    val appClientId = System.getenv("ACCEPTANCE_APP_CLIENT_ID").orEmpty()
    val apiUrl = System.getenv("ACCEPTANCE_API_URL").orEmpty()
    val cognitoConfig = appClientId.takeIf { it.isNotBlank() }?.let { CognitoConfig(userPoolId.substringBefore('_'), userPoolId, it) }
    val workouts = if (cognitoConfig != null && apiUrl.isNotBlank()) ApiWorkoutLogger(cognitoConfig, apiUrl) else null
    val restSettings = if (cognitoConfig != null && apiUrl.isNotBlank()) ApiRestSettingsSetter(cognitoConfig, apiUrl) else null
    val dataTableName = System.getenv("DATA_TABLE_NAME")?.takeIf { it.isNotBlank() } ?: DEFAULT_DATA_TABLE
    val dynamoDb = DynamoDbClient.create()
    val cognito = CognitoIdentityProviderClient.create()
    val codeStore = DynamoDbCodeStore(dynamoDb, tableName)
    val signUps = DynamoDbSignUpCount(dynamoDb, tableName)
    val cap = System.getenv("SIGN_UP_CAP")?.toIntOrNull() ?: HelperProtocol.DEFAULT_SIGN_UP_CAP
    val userPoolAdmin = CognitoUserPoolAdmin(cognito, userPoolId)
    val service =
        HelperService(
            codeStore,
            userPoolAdmin,
            workouts,
            DynamoDbUserDataReset(cognito, userPoolId, dynamoDb, dataTableName),
            cognitoConfig?.let { CognitoFixedAccountPreparer(it, codeStore, userPoolAdmin, signUps, cap) },
            signUps,
            secretsManagerAccessCode(),
            CognitoProviderNoticeReset(cognito, userPoolId, dynamoDb, dataTableName),
            restSettings,
        )
    serve(service, loopbackServerSocket(port))
}

/**
 * ARCH-004 D-8: the stand-in provider's access code, read with the test role's `secretsmanager:GetSecretValue` from the secret
 * TEST_PROVIDER_SECRET_NAME (default `fiare/dev/test-provider`), field `accessCode`, at each request (not kept). Never printed;
 * a failure names only the error's class (the generic handler of [answer]).
 */
private fun secretsManagerAccessCode(): () -> String {
    val name = System.getenv("TEST_PROVIDER_SECRET_NAME")?.takeIf { it.isNotBlank() } ?: DEFAULT_PROVIDER_SECRET
    val client by lazy { SecretsManagerClient.create() }
    return {
        val secret = client.getSecretValue { it.secretId(name) }.secretString()
        checkNotNull(Json.parseToJsonElement(secret).jsonObject["accessCode"]?.jsonPrimitive?.content) { "the secret has no accessCode" }
    }
}

private const val DEFAULT_PROVIDER_SECRET = "fiare/dev/test-provider"

/** The helper's socket: on the loopback address only, never reachable from outside the runner (Q-TASK-12-3). */
fun loopbackServerSocket(port: Int): ServerSocket = ServerSocket(port, 50, InetAddress.getLoopbackAddress())

/** Answers each connection on [server] (bound to the loopback address only) on its own virtual thread. */
fun serve(service: HelperService, server: ServerSocket) {
    println("acceptance helper listening on ${server.inetAddress.hostAddress}:${server.localPort}")
    System.out.flush()
    Executors.newVirtualThreadPerTaskExecutor().use { executor ->
        while (!server.isClosed) {
            val socket = runCatching { server.accept() }.getOrNull() ?: break
            executor.submit { answer(service, socket) }
        }
    }
}

private fun answer(service: HelperService, socket: Socket) {
    socket.use {
        val response =
            try {
                val line = it.getInputStream().bufferedReader().readLine().orEmpty()
                service.handle(HelperProtocol.json.decodeFromString(HelperRequest.serializer(), line))
            } catch (e: Exception) {
                // Only the class: an AWS error message may name the user.
                System.err.println("acceptance helper: request failed (${e::class.simpleName})")
                HelperResponse(ok = false, error = "request failed (${e::class.simpleName})")
            }
        it.getOutputStream().write((HelperProtocol.json.encodeToString(HelperResponse.serializer(), response) + "\n").toByteArray())
        it.getOutputStream().flush()
    }
}
