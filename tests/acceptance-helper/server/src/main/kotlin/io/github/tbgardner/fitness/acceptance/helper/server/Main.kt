package io.github.tbgardner.fitness.acceptance.helper.server

import io.github.tbgardner.fitness.acceptance.helper.HelperProtocol
import io.github.tbgardner.fitness.acceptance.helper.HelperRequest
import io.github.tbgardner.fitness.acceptance.helper.HelperResponse
import io.github.tbgardner.fitness.shared.auth.CognitoConfig
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import kotlin.system.exitProcess

/** The dev code catcher's table (DES-001 §10). */
const val DEFAULT_CODE_TABLE = "fitness-test-codes-dev"

/**
 * Starts the helper. Environment: ACCEPTANCE_USER_POOL_ID (required), CODE_TABLE_NAME (default fitness-test-codes-dev),
 * HELPER_PORT (default [HelperProtocol.DEFAULT_PORT]); AWS credentials (the test role) and AWS_REGION as the AWS SDK reads them.
 * ACCEPTANCE_APP_CLIENT_ID and ACCEPTANCE_API_URL (the mobile app client and the API address) turn on logWorkout (FLC-004).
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
    val workouts =
        if (appClientId.isNotBlank() && apiUrl.isNotBlank()) {
            ApiWorkoutLogger(CognitoConfig(userPoolId.substringBefore('_'), userPoolId, appClientId), apiUrl)
        } else {
            null
        }
    val service =
        HelperService(
            DynamoDbCodeStore(DynamoDbClient.create(), tableName),
            CognitoUserPoolAdmin(CognitoIdentityProviderClient.create(), userPoolId),
            workouts,
        )
    serve(service, loopbackServerSocket(port))
}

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
