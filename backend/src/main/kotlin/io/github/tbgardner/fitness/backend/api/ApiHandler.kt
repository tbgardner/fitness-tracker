package io.github.tbgardner.fitness.backend.api

import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.RequestStreamHandler
import io.github.tbgardner.fitness.backend.deletion.AppleAccessEnding
import io.github.tbgardner.fitness.backend.deletion.AppleApiRevoker
import io.github.tbgardner.fitness.backend.deletion.CognitoAccountAdmin
import io.github.tbgardner.fitness.backend.deletion.CognitoAppleIdentities
import io.github.tbgardner.fitness.backend.deletion.LambdaDeletionStarter
import io.github.tbgardner.fitness.backend.deletion.RequestAccountDeletion
import io.github.tbgardner.fitness.backend.deletion.SecretsManagerAppleKey
import io.github.tbgardner.fitness.backend.exercise.Catalogue
import io.github.tbgardner.fitness.backend.exercise.CreateExercise
import io.github.tbgardner.fitness.backend.exercise.DynamoDbExerciseStore
import io.github.tbgardner.fitness.backend.exercise.ListExercises
import io.github.tbgardner.fitness.backend.federation.DynamoDbAppleTokens
import io.github.tbgardner.fitness.backend.profile.AcceptPrivacyNotice
import io.github.tbgardner.fitness.backend.profile.CognitoAccountDirectory
import io.github.tbgardner.fitness.backend.profile.DynamoDbProfileStore
import io.github.tbgardner.fitness.backend.profile.EnsureProfile
import io.github.tbgardner.fitness.backend.profile.GetProfile
import io.github.tbgardner.fitness.backend.profile.NoticeGate
import io.github.tbgardner.fitness.backend.rest.DynamoDbRestStore
import io.github.tbgardner.fitness.backend.rest.GetRestSettings
import io.github.tbgardner.fitness.backend.rest.RestSettingsReader
import io.github.tbgardner.fitness.backend.rest.SetRestTime
import io.github.tbgardner.fitness.backend.rest.SetRestTimer
import io.github.tbgardner.fitness.backend.workout.CreateWorkout
import io.github.tbgardner.fitness.backend.workout.DeleteWorkout
import io.github.tbgardner.fitness.backend.workout.DynamoDbWorkoutStore
import io.github.tbgardner.fitness.backend.workout.GetPreviousPerformance
import io.github.tbgardner.fitness.backend.workout.GetWorkout
import io.github.tbgardner.fitness.backend.workout.ListPersonalRecords
import io.github.tbgardner.fitness.backend.workout.ListWorkouts
import io.github.tbgardner.fitness.backend.workout.UpdateWorkout
import io.github.tbgardner.fitness.backend.workout.VisibleExercises
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.lambda.LambdaClient
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient
import java.io.InputStream
import java.io.OutputStream

/** Environment variable with the name of the table, `fitness-<env>` (set by the CDK stack). */
const val ENV_TABLE_NAME = "TABLE_NAME"

/** Environment variable with the id of the user pool of the same stack (set by the CDK stack). */
const val ENV_USER_POOL_ID = "USER_POOL_ID"

/** Environment variable with the ARN of the account-deletion function of the same stack (set by the CDK stack). */
const val ENV_DELETION_FUNCTION_NAME = "DELETION_FUNCTION_NAME"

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

/**
 * Every operation the function serves. [acceptPrivacyNotice] and [noticeGate] (ARCH-004 D-4) default to none, so that the
 * acceptance stand-in (tests/acceptance-helper, COMP-11) compiles until its own change adds them (Q-TASK-18-1).
 */
fun apiRouter(
    getProfile: GetProfile,
    listExercises: ListExercises,
    createExercise: CreateExercise,
    requestAccountDeletion: RequestAccountDeletion,
    createWorkout: CreateWorkout,
    getWorkout: GetWorkout,
    updateWorkout: UpdateWorkout,
    deleteWorkout: DeleteWorkout,
    getPreviousPerformance: GetPreviousPerformance,
    listWorkouts: ListWorkouts,
    listPersonalRecords: ListPersonalRecords,
    getRestSettings: GetRestSettings,
    setRestTimer: SetRestTimer,
    setRestTime: SetRestTime,
    acceptPrivacyNotice: AcceptPrivacyNotice? = null,
    noticeGate: NoticeGate? = null,
): Router = Router(
    listOf(
        getProfile.operation(),
        listExercises.operation(),
        createExercise.operation(),
        requestAccountDeletion.operation(),
        createWorkout.operation(),
        getWorkout.operation(),
        updateWorkout.operation(),
        deleteWorkout.operation(),
        getPreviousPerformance.operation(),
        listWorkouts.operation(),
        listPersonalRecords.operation(),
        getRestSettings.operation(),
        setRestTimer.operation(),
        setRestTime.operation(),
    ) + listOfNotNull(acceptPrivacyNotice?.operation()),
    gate = { caller -> noticeGate?.check(caller) },
)

private fun productionRouter(): Router {
    val dynamoDb = DynamoDbClient.create()
    val tableName = requireEnv(ENV_TABLE_NAME)
    val cognito = CognitoIdentityProviderClient.create()
    val userPoolId = requireEnv(ENV_USER_POOL_ID)
    val accounts = CognitoAccountDirectory(cognito, userPoolId)
    val profiles = DynamoDbProfileStore(dynamoDb, tableName)
    val ensureProfile = EnsureProfile(profiles = profiles, accounts = accounts)
    val requestAccountDeletion =
        RequestAccountDeletion(
            disabler = CognitoAccountAdmin(cognito, userPoolId),
            starter = LambdaDeletionStarter(LambdaClient.create(), requireEnv(ENV_DELETION_FUNCTION_NAME)),
            apple = AppleAccessEnding(
                identities = CognitoAppleIdentities(cognito, userPoolId),
                tokens = DynamoDbAppleTokens(dynamoDb, tableName),
                revoker = AppleApiRevoker(SecretsManagerAppleKey(SecretsManagerClient.create())),
            ),
        )
    val exercises = DynamoDbExerciseStore(dynamoDb, tableName)
    val catalogue = Catalogue.bundled()
    val workouts = DynamoDbWorkoutStore(dynamoDb, tableName)
    val visibleExercises = VisibleExercises(catalogue, exercises)
    val restStore = DynamoDbRestStore(dynamoDb, tableName)
    val restSettings = RestSettingsReader(catalogue, restStore)
    return apiRouter(
        GetProfile(ensureProfile),
        ListExercises(catalogue, exercises),
        CreateExercise(catalogue, exercises, ensureProfile),
        requestAccountDeletion,
        CreateWorkout(visibleExercises, workouts, ensureProfile),
        GetWorkout(visibleExercises, workouts),
        UpdateWorkout(visibleExercises, workouts, ensureProfile),
        DeleteWorkout(workouts),
        GetPreviousPerformance(visibleExercises, workouts),
        ListWorkouts(visibleExercises, workouts),
        ListPersonalRecords(visibleExercises, workouts),
        GetRestSettings(restSettings),
        SetRestTimer(restSettings, restStore, ensureProfile),
        SetRestTime(restSettings, restStore, visibleExercises, ensureProfile),
        AcceptPrivacyNotice(profiles, accounts, accounts, ensureProfile),
        NoticeGate(profiles, accounts),
    )
}

private fun requireEnv(name: String): String = checkNotNull(System.getenv(name)) { "environment variable $name is not set" }
