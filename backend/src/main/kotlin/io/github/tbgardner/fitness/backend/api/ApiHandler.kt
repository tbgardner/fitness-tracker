package io.github.tbgardner.fitness.backend.api

import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.RequestStreamHandler
import io.github.tbgardner.fitness.backend.exercise.Catalogue
import io.github.tbgardner.fitness.backend.exercise.CreateExercise
import io.github.tbgardner.fitness.backend.exercise.DynamoDbExerciseStore
import io.github.tbgardner.fitness.backend.exercise.ListExercises
import io.github.tbgardner.fitness.backend.profile.CognitoAccountDirectory
import io.github.tbgardner.fitness.backend.profile.DynamoDbProfileStore
import io.github.tbgardner.fitness.backend.profile.EnsureProfile
import io.github.tbgardner.fitness.backend.profile.GetProfile
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import java.io.InputStream
import java.io.OutputStream

/** Environment variable with the name of the table, `fitness-<env>` (set by the CDK stack). */
const val ENV_TABLE_NAME = "TABLE_NAME"

/** Environment variable with the id of the user pool of the same stack (set by the CDK stack). */
const val ENV_USER_POOL_ID = "USER_POOL_ID"

/**
 * Lambda entry point of the API service (COMP-6, DES-001 D-3, D-4):
 * `io.github.tbgardner.fitness.backend.api.ApiHandler::handleRequest`.
 * The no-argument constructor builds the AWS clients, so they are part of the SnapStart snapshot.
 */
class ApiHandler(private val router: Router) : RequestStreamHandler {
    constructor() : this(productionRouter())

    override fun handleRequest(input: InputStream, output: OutputStream, context: Context) {
        val response = router.route(input.readBytes().decodeToString()) { context.logger.log(it + "\n") }
        val result =
            buildJsonObject {
                put("statusCode", response.status)
                putJsonObject("headers") { put("content-type", "application/json") }
                put("body", response.body)
                put("isBase64Encoded", false)
            }
        output.write(result.toString().encodeToByteArray())
    }
}

/** Every operation the function serves. */
fun apiRouter(getProfile: GetProfile, listExercises: ListExercises, createExercise: CreateExercise): Router =
    Router(listOf(getProfile.operation(), listExercises.operation(), createExercise.operation()))

private fun productionRouter(): Router {
    val dynamoDb = DynamoDbClient.create()
    val tableName = requireEnv(ENV_TABLE_NAME)
    val ensureProfile =
        EnsureProfile(
            profiles = DynamoDbProfileStore(dynamoDb, tableName),
            accounts = CognitoAccountDirectory(CognitoIdentityProviderClient.create(), requireEnv(ENV_USER_POOL_ID)),
        )
    val exercises = DynamoDbExerciseStore(dynamoDb, tableName)
    val catalogue = Catalogue.bundled()
    return apiRouter(GetProfile(ensureProfile), ListExercises(catalogue, exercises), CreateExercise(catalogue, exercises, ensureProfile))
}

private fun requireEnv(name: String): String = checkNotNull(System.getenv(name)) { "environment variable $name is not set" }
