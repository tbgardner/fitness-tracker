package io.github.tbgardner.fitness.acceptance.helper.server

import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper
import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelperException
import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import io.github.tbgardner.fitness.acceptance.helper.CodeKind
import io.github.tbgardner.fitness.acceptance.helper.HelperProtocol
import io.github.tbgardner.fitness.acceptance.helper.HelperRequest
import io.github.tbgardner.fitness.acceptance.helper.HelperRestKept
import io.github.tbgardner.fitness.acceptance.helper.HelperRestSettings
import io.github.tbgardner.fitness.acceptance.helper.HelperSet
import io.github.tbgardner.fitness.acceptance.helper.HelperWorkout
import io.github.tbgardner.fitness.acceptance.helper.HelperWorkoutExercise
import io.github.tbgardner.fitness.acceptance.helper.ProviderAccount
import io.github.tbgardner.fitness.acceptance.helper.ProviderAccounts
import io.github.tbgardner.fitness.acceptance.helper.StandInProvider
import io.github.tbgardner.fitness.acceptance.helper.StoredCode
import kotlinx.coroutines.runBlocking
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminDeleteUserAttributesRequest
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminDeleteUserAttributesResponse
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminGetUserRequest
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminGetUserResponse
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest
import software.amazon.awssdk.services.dynamodb.model.DeleteItemResponse
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class HelperServiceTest {
    private val queried = mutableListOf<Pair<String, CodeKind>>()
    private val deleted = mutableListOf<String>()
    private val askedFor = mutableListOf<String>()
    private val codes =
        CodeStore { email, kind ->
            queried += email to kind
            if (email == "pending@example.com" && kind == CodeKind.VERIFY) StoredCode("123456", "2026-12-04T10:00:00Z") else null
        }
    private val users =
        object : UserPoolAdmin {
            override fun status(email: String) = if (email.lowercase() ==
                "pending@example.com"
            ) {
                AccountStatus.PENDING
            } else {
                AccountStatus.NONE
            }

            override fun delete(email: String): Boolean {
                deleted += email
                return email.lowercase() == "pending@example.com"
            }

            override fun exists(username: String): Boolean {
                askedFor += username
                return username == "TestGoogle_newuser-notice-delete"
            }
        }
    private val logged = mutableListOf<Triple<String, String, HelperWorkout>>()
    private val workouts =
        WorkoutLogger { email, password, workout ->
            logged += Triple(email, password, workout)
            "workout-1"
        }
    private val service = HelperService(codes, users, workouts)
    private val squat =
        HelperWorkout("2026-03-01T10:00", "+01:00", listOf(HelperWorkoutExercise("back-squat", listOf(HelperSet(5, 105.0)))))

    private fun logRequest(email: String? = "lifter@example.com", password: String? = "Lift2026", workout: HelperWorkout? = squat) =
        HelperRequest(HelperProtocol.OP_LOG_WORKOUT, email = email, password = password, workout = workout)

    @Test
    fun logWorkoutLogsThroughTheLoggerAndAnswersTheWorkoutId() {
        val response = service.handle(logRequest())
        assertTrue(response.ok)
        assertEquals("workout-1", response.workoutId)
        assertEquals(listOf(Triple("lifter@example.com", "Lift2026", squat)), logged)
    }

    @Test
    fun logWorkoutRefusesWhatItCannotDoWithoutNamingTheUser() {
        val refused =
            listOf(
                service.handle(logRequest(email = "lifter@example.org")),
                service.handle(logRequest(password = null)),
                service.handle(logRequest(password = "")),
                service.handle(logRequest(workout = null)),
                HelperService(codes, users).handle(logRequest()),
            )
        refused.forEach { response ->
            assertFalse(response.ok)
            assertFalse(response.error.orEmpty().contains("lifter"), response.error)
            assertFalse(response.error.orEmpty().contains("Lift2026"), response.error)
        }
        assertTrue(logged.isEmpty())
    }

    // PLAN-006/TASK-8: setRestSettings sets the rest settings through the API as the test user.
    private val restSet = mutableListOf<Triple<String, String, HelperRestSettings>>()
    private val restService =
        HelperService(
            codes,
            users,
            restSettings = { email, password, settings ->
                restSet += Triple(email, password, settings)
                HelperRestKept(timerOn = settings.timerOn == true, ownSeconds = settings.seconds)
            },
        )

    private fun restRequest(
        email: String? = "lifter@example.com",
        password: String? = "Lift2026",
        settings: HelperRestSettings? = HelperRestSettings(exerciseId = "back-squat", seconds = 15),
    ) = HelperRequest(HelperProtocol.OP_SET_REST_SETTINGS, email = email, password = password, restSettings = settings)

    @Test
    fun setRestSettingsPassesTheOwnRestTimeAndTheTimerToTheSetter() {
        assertEquals(HelperRestKept(timerOn = false, ownSeconds = 15), restService.handle(restRequest()).restKept)
        assertEquals(
            HelperRestKept(timerOn = true),
            restService.handle(restRequest(settings = HelperRestSettings(timerOn = true))).restKept,
        )
        assertEquals(
            listOf(
                Triple("lifter@example.com", "Lift2026", HelperRestSettings(exerciseId = "back-squat", seconds = 15)),
                Triple("lifter@example.com", "Lift2026", HelperRestSettings(timerOn = true)),
            ),
            restSet,
        )
    }

    @Test
    fun setRestSettingsRefusesWhatItCannotDoWithoutNamingTheUser() {
        val refused =
            listOf(
                restService.handle(restRequest(email = "lifter@example.org")),
                restService.handle(restRequest(password = null)),
                restService.handle(restRequest(settings = null)),
                restService.handle(restRequest(settings = HelperRestSettings())),
                restService.handle(restRequest(settings = HelperRestSettings(exerciseId = "back-squat"))),
                restService.handle(restRequest(settings = HelperRestSettings(seconds = 15))),
                HelperService(codes, users).handle(restRequest()),
            )
        refused.forEach { response ->
            assertFalse(response.ok)
            assertFalse(response.error.orEmpty().contains("lifter"), response.error)
            assertFalse(response.error.orEmpty().contains("Lift2026"), response.error)
        }
        assertTrue(restSet.isEmpty())
    }

    @Test
    fun logWorkoutRefusesAFixedHourOfTodayAlsoWhenItHasPassed() {
        val evening = java.time.Clock.fixed(java.time.Instant.parse("2026-12-29T22:30:00Z"), java.time.ZoneOffset.UTC)
        val service = HelperService(codes, users, workouts, clock = evening)

        fun accepted(dateTime: String, offset: String) =
            service.handle(logRequest(workout = squat.copy(dateTime = dateTime, offset = offset))).ok
        assertFalse(accepted("2026-12-29T10:00", "+00:00"))
        assertTrue(accepted("2026-12-29T00:00", "+00:00"))
        assertTrue(accepted("2026-12-28T10:00", "+00:00"))
        // Two hours further east it is the 30th already.
        assertFalse(accepted("2026-12-30T00:15", "+02:00"))
        assertTrue(accepted("2026-12-30T00:00", "+02:00"))
        assertTrue(accepted("2026-12-29T10:00", "+02:00"))
        assertEquals(4, logged.size)
    }

    @Test
    fun aRequestNeverShowsThePasswordOrTheEmail() {
        val text = logRequest().toString()
        assertFalse(text.contains("Lift2026"), text)
        assertFalse(text.contains("lifter"), text)
    }

    @Test
    fun theHelperWorkoutBecomesCreateWorkoutsInput() {
        val input = squat.toInput()
        assertEquals("2026-03-01T10:00", input.performedAt.dateTime.toString())
        assertEquals("+01:00", input.performedAt.offset.toString())
        assertEquals("back-squat", input.exercises.single().exerciseId)
        assertEquals(5, input.exercises.single().sets.single().reps)
        assertEquals(105.0, input.exercises.single().sets.single().weightKg)
    }

    @Test
    fun newestCodeQueriesTheLowerCasedEmailAndKind() {
        val response = service.handle(HelperRequest(HelperProtocol.OP_NEWEST_CODE, email = " Pending@Example.com ", kind = "VERIFY"))
        assertTrue(response.ok)
        assertEquals("123456", response.code)
        assertEquals("2026-12-04T10:00:00Z", response.storedAt)
        assertEquals(listOf("pending@example.com" to CodeKind.VERIFY), queried)
    }

    @Test
    fun noStoredCodeIsAnEmptyAnswer() {
        val response = service.handle(HelperRequest(HelperProtocol.OP_NEWEST_CODE, email = "pending@example.com", kind = "RESET"))
        assertTrue(response.ok)
        assertNull(response.code)
    }

    @Test
    fun onlyTestUsersAreAccepted() {
        for (op in listOf(HelperProtocol.OP_NEWEST_CODE, HelperProtocol.OP_ACCOUNT_STATUS, HelperProtocol.OP_DELETE_USER)) {
            val response = service.handle(HelperRequest(op, email = "someone@example.org", kind = "VERIFY"))
            assertFalse(response.ok)
            assertFalse(response.error.orEmpty().contains("someone"))
        }
        assertTrue(queried.isEmpty())
        assertTrue(deleted.isEmpty())
    }

    @Test
    fun anUnknownKindOrOperationIsRefused() {
        assertFalse(service.handle(HelperRequest(HelperProtocol.OP_NEWEST_CODE, email = "a@example.com", kind = "OTHER")).ok)
        assertFalse(service.handle(HelperRequest("scan")).ok)
    }

    @Test
    fun theHelperListensOnTheLoopbackAddressOnly() {
        loopbackServerSocket(0).use { socket ->
            assertTrue(socket.inetAddress.isLoopbackAddress)
            assertFalse(socket.inetAddress.isAnyLocalAddress)
        }
    }

    @Test
    fun theClientTalksToTheHelperOverLoopback() {
        val server = loopbackServerSocket(0)
        val serving = thread { serve(service, server) }
        try {
            val helper = AcceptanceHelper("127.0.0.1", server.localPort)
            runBlocking {
                helper.ping()
                assertEquals(StoredCode("123456", "2026-12-04T10:00:00Z"), helper.newestCode("pending@example.com", CodeKind.VERIFY))
                assertNull(helper.newestCode("pending@example.com", CodeKind.RESET))
                assertEquals(AccountStatus.PENDING, helper.accountStatus("pending@example.com"))
                assertEquals(AccountStatus.NONE, helper.accountStatus("unknown@example.com"))
                assertTrue(helper.deleteUser("pending@example.com"))
                assertFalse(helper.deleteUser("unknown@example.com"))
                assertFailsWith<AcceptanceHelperException> { helper.accountStatus("someone@example.org") }
                assertEquals("workout-1", helper.logWorkout("lifter@example.com", "Lift2026", squat))
            }
        } finally {
            server.close()
            serving.join(5_000)
        }
    }

    // FLC-046: resetUserData, only for fixed test accounts.
    private val resetFor = mutableListOf<String>()
    private val resetService =
        HelperService(
            codes,
            users,
            workouts,
            userData = { email ->
                resetFor += email
                3
            },
        )

    @Test
    fun resetUserDataResetsAFixedAccountAndAnswersHowManyItemsWentAway() {
        val response = resetService.handle(HelperRequest(HelperProtocol.OP_RESET_USER_DATA, email = "User+Fixed-int-ab12cd@Example.com"))
        assertTrue(response.ok)
        assertEquals(3, response.removed)
        assertEquals(listOf("User+Fixed-int-ab12cd@Example.com"), resetFor)
    }

    @Test
    fun resetUserDataRefusesATestUserThatIsNotAFixedAccount() {
        val response = resetService.handle(HelperRequest(HelperProtocol.OP_RESET_USER_DATA, email = "user+run1-x@example.com"))
        assertFalse(response.ok)
        assertTrue(resetFor.isEmpty())
    }

    @Test
    fun resetUserDataRefusesAnAddressOutsideExampleCom() {
        val response = resetService.handle(HelperRequest(HelperProtocol.OP_RESET_USER_DATA, email = "user+fixed-int-ab@gmail.com"))
        assertFalse(response.ok)
        assertTrue(resetFor.isEmpty())
    }

    @Test
    fun resetUserDataNeedsTheDataTable() {
        val response = service.handle(HelperRequest(HelperProtocol.OP_RESET_USER_DATA, email = "user+fixed-int-ab@example.com"))
        assertFalse(response.ok)
    }

    @Test
    fun prepareFixedAccountPreparesThenResetsAndSaysWhetherItSignedUp() {
        val prepared = mutableListOf<Pair<String, String>>()
        val service = HelperService(codes, users, workouts, { 2 }, { email, password ->
            prepared += email to password
            true
        })
        val response =
            service.handle(
                HelperRequest(HelperProtocol.OP_PREPARE_FIXED_ACCOUNT, email = "user+fixed-web-ab12@example.com", password = "Lift2026"),
            )
        assertTrue(response.ok)
        assertEquals(true, response.created)
        assertEquals(2, response.removed)
        assertEquals(listOf("user+fixed-web-ab12@example.com" to "Lift2026"), prepared)
    }

    @Test
    fun prepareFixedAccountRefusesOtherTestUsersAndAMissingPassword() {
        val service = HelperService(codes, users, workouts, { 0 }, { _, _ -> fail("must not prepare") })
        assertFalse(
            service.handle(HelperRequest(HelperProtocol.OP_PREPARE_FIXED_ACCOUNT, email = "user+x@example.com", password = "Lift2026")).ok,
        )
        assertFalse(service.handle(HelperRequest(HelperProtocol.OP_PREPARE_FIXED_ACCOUNT, email = "user+fixed-web-ab@example.com")).ok)
    }

    // FLC-047: the month's sign-ups, and no new fixed account past the cap.
    @Test
    fun signUpsThisMonthAnswersTheCount() {
        val service = HelperService(codes, users, signUps = { 8123 })
        assertEquals(8123, service.handle(HelperRequest(HelperProtocol.OP_SIGN_UPS_THIS_MONTH)).count)
        assertFalse(HelperService(codes, users).handle(HelperRequest(HelperProtocol.OP_SIGN_UPS_THIS_MONTH)).ok)
    }

    @Test
    fun prepareFixedAccountAtTheCapAnswersTheCapErrorWithoutAnEmail() {
        val service =
            HelperService(codes, users, workouts, { 0 }, { _, _ -> throw SignUpCapReached(signUpCapMessage(9000, 9000)) })
        val response =
            service.handle(
                HelperRequest(HelperProtocol.OP_PREPARE_FIXED_ACCOUNT, email = "user+fixed-web-ab@example.com", password = "Lift2026"),
            )
        assertFalse(response.ok)
        val error = response.error.orEmpty()
        assertTrue(error.startsWith(HelperProtocol.SIGN_UP_CAP_ERROR), error)
        assertTrue(error.contains("(9000/9000)"), error)
        assertFalse(error.contains("@"), error)
    }

    @Test
    fun theCapMessageNamesTheFirstDayOfNextMonthInUtc() {
        assertEquals(
            "monthly test sign-up cap reached (9001/9000): no new test users until 2027-01-01",
            signUpCapMessage(9001, 9000, java.time.Instant.parse("2026-12-31T23:30:00Z")),
        )
    }

    @Test
    fun `the access code of the stand-in's page is answered, and refused where there is none`() {
        val with = HelperService(codes, users, null, providerAccessCode = { "the-code" })
        assertEquals("the-code", with.handle(HelperRequest(HelperProtocol.OP_TEST_PROVIDER_ACCESS_CODE)).code)
        val without = HelperService(codes, users, null).handle(HelperRequest(HelperProtocol.OP_TEST_PROVIDER_ACCESS_CODE))
        assertFalse(without.ok)
    }

    // FLC-077: the resets of a provider account: the notice only for new.provider1 (Google) and new.apple (Apple), the user data also
    // for returning-google, returning-apple (FLC-078) and hidden-apple (FLC-080).
    private val userDataOnly = listOf(ProviderAccounts.returningGoogle, ProviderAccounts.returningApple, ProviderAccounts.hiddenApple)
    private val noticeResetFor = mutableListOf<String>()
    private val providerResets =
        HelperService(
            codes,
            users,
            userData = { username ->
                resetFor += username
                3
            },
            providerNotice = { username ->
                noticeResetFor += username
                if (username == ProviderAccounts.newApple.userName) 0 else 2
            },
        )
    private val resetOps =
        mapOf(
            HelperProtocol.OP_RESET_PROVIDER_NOTICE to ProviderAccounts.noticeStep,
            HelperProtocol.OP_RESET_PROVIDER_USER_DATA to ProviderAccounts.userDataReset,
        )

    private fun resetRequest(op: String, account: ProviderAccount) =
        HelperRequest(op, provider = account.provider.identityProvider, accountId = account.accountId())

    @Test
    fun `the client resets the notice-step accounts by their user names`() {
        val google = ProviderAccounts.newProvider1
        val apple = ProviderAccounts.newApple
        val server = loopbackServerSocket(0)
        val serving = thread { serve(providerResets, server) }
        try {
            val helper = AcceptanceHelper("127.0.0.1", server.localPort)
            runBlocking {
                assertEquals(2, helper.resetProviderNotice(google.provider, google.accountId()))
                assertEquals(0, helper.resetProviderNotice(apple.provider, apple.accountId()), "no user yet: ok, nothing removed")
                assertEquals(3, helper.resetProviderUserData(google.provider, google.accountId()))
                assertFailsWith<AcceptanceHelperException> { helper.resetProviderNotice(StandInProvider.APPLE, google.accountId()) }
            }
        } finally {
            server.close()
            serving.join(5_000)
        }
        assertEquals(listOf(google.userName, apple.userName), noticeResetFor)
        assertEquals(listOf(google.userName), resetFor)
    }

    @Test
    fun `the user-data reset accepts the returning and the hidden Apple accounts`() {
        for (account in userDataOnly) {
            val response = providerResets.handle(resetRequest(HelperProtocol.OP_RESET_PROVIDER_USER_DATA, account))
            assertTrue(response.ok, response.error)
            assertEquals(3, response.removed)
        }
        assertEquals(userDataOnly.map { it.userName }, resetFor)
        assertTrue(noticeResetFor.isEmpty())
    }

    @Test
    fun `the notice reset refuses the returning and the hidden Apple accounts`() {
        for (account in userDataOnly) {
            assertFalse(providerResets.handle(resetRequest(HelperProtocol.OP_RESET_PROVIDER_NOTICE, account)).ok, account.key)
        }
        assertTrue(noticeResetFor.isEmpty())
        assertTrue(resetFor.isEmpty())
    }

    @Test
    fun `the provider resets refuse every account outside their list`() {
        val id = ProviderAccounts.newProvider1.accountId()
        val returningId = ProviderAccounts.returningGoogle.accountId()
        for ((op, accepted) in resetOps) {
            val refused =
                (ProviderAccounts.fixed + ProviderAccounts.newUsers - accepted.toSet())
                    .map { it.provider.identityProvider to it.accountId() } +
                    listOf("TestApple" to id, "TestApple" to returningId, "Google" to id) +
                    listOf("TestGoogle" to "someone", "TestGoogle" to null, null to id)
            for ((provider, accountId) in refused) {
                val response = providerResets.handle(HelperRequest(op, provider = provider, accountId = accountId))
                assertFalse(response.ok, "$op $provider $accountId")
                if (accountId != null) assertFalse(response.error.orEmpty().contains(accountId), response.error)
            }
        }
        assertTrue(noticeResetFor.isEmpty())
        assertTrue(resetFor.isEmpty())
    }

    @Test
    fun `the provider resets need their configuration`() {
        for (op in resetOps.keys) {
            val response = service.handle(resetRequest(op, ProviderAccounts.newProvider1))
            assertFalse(response.ok)
            assertTrue(response.error.orEmpty().contains("not configured"), response.error)
        }
    }

    // FLC-080: providerUserExists, only for the new-user accounts.
    @Test
    fun `the client asks whether a new-user account exists`() {
        val server = loopbackServerSocket(0)
        val serving = thread { serve(service, server) }
        try {
            val helper = AcceptanceHelper("127.0.0.1", server.localPort)
            runBlocking {
                for (account in ProviderAccounts.newUsers) {
                    val exists = helper.providerUserExists(account.provider, account.accountId())
                    assertEquals(account.key == "notice-delete", exists, account.key)
                }
                assertFailsWith<AcceptanceHelperException> { helper.providerUserExists(StandInProvider.APPLE, "newuser-notice-delete") }
            }
        } finally {
            server.close()
            serving.join(5_000)
        }
        assertEquals(ProviderAccounts.newUsers.map { it.userName }, askedFor)
        assertTrue(deleted.isEmpty())
    }

    @Test
    fun `providerUserExists refuses every account outside the new-user ones`() {
        val id = "newuser-notice-delete"
        val refused =
            ProviderAccounts.fixed.map { it.provider.identityProvider to it.accountId() } +
                listOf("TestApple" to id, "Google" to id, "TestGoogle" to "someone", "TestGoogle" to null, null to id)
        for ((provider, accountId) in refused) {
            val response =
                service.handle(HelperRequest(HelperProtocol.OP_PROVIDER_USER_EXISTS, provider = provider, accountId = accountId))
            assertFalse(response.ok, "$provider $accountId")
            assertNull(response.exists)
            if (accountId != null) assertFalse(response.error.orEmpty().contains(accountId), response.error)
        }
        assertTrue(askedFor.isEmpty())
    }

    @Test
    fun `in dev providerUserExists only reads the user`() {
        assertTrue(CognitoUserPoolAdmin(fakeCognito(mapOf("sub" to "sub-1")), "pool").exists("TestGoogle_a"))
        assertFalse(CognitoUserPoolAdmin(fakeCognito(null), "pool").exists("TestApple_a"))
        assertEquals(listOf("get pool TestGoogle_a", "get pool TestApple_a"), awsCalls)
    }

    /** Records the calls to AWS. Any other AWS call (deleting the user, say) fails: the SDK's interfaces refuse it. */
    private val awsCalls = mutableListOf<String>()

    private fun fakeCognito(attributes: Map<String, String>?) = object : CognitoIdentityProviderClient {
        override fun adminGetUser(request: AdminGetUserRequest): AdminGetUserResponse {
            awsCalls += "get ${request.userPoolId()} ${request.username()}"
            attributes ?: throw UserNotFoundException.builder().build()
            return AdminGetUserResponse.builder()
                .userAttributes(attributes.map { (name, value) -> AttributeType.builder().name(name).value(value).build() })
                .build()
        }

        override fun adminDeleteUserAttributes(request: AdminDeleteUserAttributesRequest): AdminDeleteUserAttributesResponse {
            awsCalls += "remove ${request.userPoolId()} ${request.username()} ${request.userAttributeNames()}"
            return AdminDeleteUserAttributesResponse.builder().build()
        }

        override fun serviceName() = "cognito-idp"

        override fun close() = Unit
    }

    private fun fakeDynamoDb(profile: Map<String, AttributeValue>) = object : DynamoDbClient {
        override fun deleteItem(request: DeleteItemRequest): DeleteItemResponse {
            awsCalls += "delete ${request.tableName()} ${request.key().getValue("PK").s()} ${request.key().getValue("SK").s()}"
            return DeleteItemResponse.builder().attributes(profile).build()
        }

        override fun serviceName() = "dynamodb"

        override fun close() = Unit
    }

    @Test
    fun `in dev the notice reset removes the version and the profile and keeps the user`() {
        val calls = listOf("get pool TestGoogle_a", "remove pool TestGoogle_a [custom:privacy_version]", "delete data USER#sub-1 PROFILE")
        val accepted = fakeCognito(mapOf("sub" to "sub-1", "custom:privacy_version" to "2026-12-07"))
        val stored = fakeDynamoDb(mapOf("PK" to AttributeValue.fromS("USER#sub-1")))
        assertEquals(2, CognitoProviderNoticeReset(accepted, "pool", stored, "data").reset("TestGoogle_a"))
        assertEquals(calls, awsCalls)

        awsCalls.clear()
        val notAccepted = fakeCognito(mapOf("sub" to "sub-1"))
        assertEquals(0, CognitoProviderNoticeReset(notAccepted, "pool", fakeDynamoDb(emptyMap()), "data").reset("TestGoogle_a"))
        assertEquals(calls, awsCalls)
    }

    @Test
    fun `in dev the notice reset of a missing user removes nothing`() {
        assertEquals(0, CognitoProviderNoticeReset(fakeCognito(null), "pool", fakeDynamoDb(emptyMap()), "data").reset("TestApple_a"))
        assertEquals(listOf("get pool TestApple_a"), awsCalls)
    }
}
