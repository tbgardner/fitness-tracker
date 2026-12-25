package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.SignInProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.assertIs
import kotlin.test.assertNotNull

/** The answer of a raw call: the status and the error `code` of the body, never the body (CP-004/NFR-2). */
data class RawAnswer(val status: Int, val errorCode: String?)

/**
 * A call of the API with the token of [app]'s session, written as JSON and sent through the test's own HTTP client: for the
 * operations COMP-1's client has no function for yet (acceptPrivacyNotice) and for the error code of the notice gate
 * (`PRIVACY_NOTICE_REQUIRED`, ARCH-004 D-4), which the shared error enum may not hold. No acceptance code refers to a request type
 * of the shared module.
 */
suspend fun ProviderApp.raw(method: String, path: String, jsonBody: String? = null): RawAnswer = withContext(Dispatchers.IO) {
    val token = assertIs<AuthResult.Success<*>>(client.accessToken(), "the session has an access token").value
        .let { (it as io.github.tbgardner.fitness.shared.auth.AccessToken).value }
    val builder = HttpRequest.newBuilder(URI.create(DevStack.API_URL.trimEnd('/') + path))
        .header("Authorization", "Bearer $token")
    if (jsonBody != null) builder.header("Content-Type", "application/json")
    builder.method(method, if (jsonBody == null) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofString(jsonBody))
    val response = HttpClient.newHttpClient().use { it.send(builder.build(), HttpResponse.BodyHandlers.ofString()) }
    val code = runCatching { Json.parseToJsonElement(response.body()).jsonObject["code"]?.jsonPrimitive?.content }.getOrNull()
    RawAnswer(response.statusCode(), code)
}

/** acceptPrivacyNotice (PUT /profile/privacy-notice) with [version]: the step's "Continue" with the box checked. */
suspend fun ProviderApp.acceptNotice(version: String): RawAnswer =
    raw("PUT", "/profile/privacy-notice", """{"privacyNoticeVersion":"$version"}""")

/** A client of the HTTP API for the session of this app. */
fun ProviderApp.api(): FitnessApiClient =
    FitnessApiClient(DevStack.API_URL, AccessTokenProvider { (client.accessToken() as? AuthResult.Success)?.value?.value })

/**
 * Puts the fixed provider account in the state of a new user at the notice step (ARCH-004 D-8, TST-004 test_data): signs in once so
 * the account exists, then removes `custom:privacy_version` and the profile item. The account is kept.
 */
suspend fun FixedProviderAccount.resetToNoticeStep() {
    val result = ProviderApp().signIn(provider, standIn)
    assertIs<AuthResult.Success<*>>(result, "given: the provider sign-in of the fixed account")
    val user = assertNotNull(ProviderAccounts.read(userName), "given: the fixed account exists")
    FixedAccounts.clearData(user.sub)
    ProviderAccounts.resetToNotAccepted(userName)
}

/**
 * Makes the fixed provider account a returning one with no data: signs in, accepts the notice with [version] when it has not,
 * and removes its workouts and custom exercises. Returns the signed-in app.
 */
suspend fun FixedProviderAccount.returning(version: String): ProviderApp {
    val app = ProviderApp()
    assertIs<AuthResult.Success<*>>(app.signIn(provider, standIn), "given: the returning provider account signs in")
    val answer = app.acceptNotice(version)
    kotlin.test.assertEquals(200, answer.status, "given: the returning account has accepted the notice")
    val user = assertNotNull(ProviderAccounts.read(userName), "given: the returning account exists")
    FixedAccounts.clearData(user.sub)
    return app
}

/** The provider of the account, for readability in tests. */
val FixedProviderAccount.signInProvider: SignInProvider get() = provider
