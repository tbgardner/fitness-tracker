package io.github.tbgardner.fitness.acceptance.helper.server.standin

import io.github.tbgardner.fitness.backend.testprovider.HttpRequest
import io.github.tbgardner.fitness.backend.testprovider.MonthlyUsage
import io.github.tbgardner.fitness.backend.testprovider.ProviderSecret
import io.github.tbgardner.fitness.backend.testprovider.SigningKey
import io.github.tbgardner.fitness.backend.testprovider.TEST_PROVIDER_CLIENT_ID
import io.github.tbgardner.fitness.backend.testprovider.TestProvider
import io.github.tbgardner.fitness.backend.testprovider.UsageStore
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets.UTF_8
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.time.Instant
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

/** What the stand-in answers: a status, headers and a body. */
class ProviderAnswer(val status: Int, val headers: Map<String, String>, val body: ByteArray)

/**
 * The local stand-in of Cognito's hosted sign-in address and of the provider page (PLAN-004/TASK-9, ARCH-004 §3.1 and D-8), so the
 * e2e cases can run before the dev stack has them. It serves, on the stand-in's https port:
 * - Cognito's `GET /oauth2/authorize` (the address `beginProviderSignIn` builds: `identity_provider` `TestApple` or `TestGoogle`,
 *   `state`, PKCE `code_challenge`), which sends the browser to the provider page;
 * - the provider page itself, `/apple/...` and `/google/...`: the real COMP-13 handler ([TestProvider]) runs in this process with an
 *   in-memory secret and usage count, so the page, its words, its cap of 45 billed users and its codes are the ones of dev;
 * - Cognito's `GET /oauth2/idpresponse`, where the provider returns: it trades the provider's code, makes or finds the federated
 *   user (`TestApple_<id>`, `TestGoogle_<id>`), and sends the browser to the app's `redirect_uri` with Cognito's own `code` and the
 *   app's `state`; or with the provider's `error`;
 * - Cognito's `POST /oauth2/token` (authorization code with the PKCE verifier, public client, no secret).
 *
 * What it does not do: the pre-sign-up trigger's join of accounts (a provider user is never joined to a password account) and
 * Cognito's own error page. A new user has no privacy-notice version, so the API asks for the notice step, as in dev ([InMemoryApi]).
 * An unverified provider email is refused as the trigger refuses it: the callback has an `error`. The access code is made at start-up
 * and told to tests only through the helper (testProviderAccessCode).
 * It prints nothing of what it handles.
 */
class ProviderStandIn(private val state: StandInState, private val tokens: TokenIssuer, private val clock: Clock = Clock.systemUTC()) {
    /** The page's access code, new at each start. A secret: never printed. */
    val accessCode: String = ByteArray(18).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

    private val signingKey = SigningKey.generate()
    private val provider =
        TestProvider({ ProviderSecret(accessCode, signingKey) }, MonthlyUsage(MemoryUsage()), clock) { /* nothing is logged */ }
    private val random = SecureRandom()
    private val pending = ConcurrentHashMap<String, Pending>()
    private val codes = ConcurrentHashMap<String, IssuedCode>()

    private class Pending(val kind: String, val redirectUri: String, val appState: String?, val challenge: String, val clientId: String)

    private class IssuedCode(val user: StandInUser, val pending: Pending, val expiresAt: Instant)

    private class MemoryUsage : UsageStore {
        private val keys = java.util.Collections.synchronizedSet(LinkedHashSet<String>())

        override fun sortKeys(month: String): List<String> = synchronized(keys) {
            keys.filter { it.startsWith("$month|") }.map { it.substringAfter('|') }
        }

        override fun putIfAbsent(month: String, sortKey: String) {
            keys += "$month|$sortKey"
        }

        override fun put(month: String, sortKey: String) {
            keys += "$month|$sortKey"
        }
    }

    fun handles(path: String): Boolean = path.startsWith("/oauth2/") || path.startsWith("/google/") || path.startsWith("/apple/")

    fun handle(method: String, path: String, host: String, headers: Map<String, String>, rawQuery: String, body: String): ProviderAnswer =
        when {
            method == "OPTIONS" -> ProviderAnswer(204, CORS, ByteArray(0))
            path == "/oauth2/authorize" && method == "GET" -> authorize(host, TestProvider.parseForm(rawQuery))
            path == "/oauth2/idpresponse" && method == "GET" -> idpResponse(host, TestProvider.parseForm(rawQuery))
            path == "/oauth2/token" && method == "POST" -> token(TestProvider.parseForm(body))
            path.startsWith("/oauth2/") -> plain(404, "not found")
            else -> {
                val answer = provider.handle(
                    HttpRequest(method, path, host, headers.mapKeys { it.key.lowercase() }, TestProvider.parseForm(rawQuery), body),
                )
                // The page's content security policy lets a form's redirect go to https and fiare: addresses only; the web app of this
                // stand-in is served over http on the loopback address, so that address is added here (dev's web app is https).
                val relaxed = answer.headers.mapValues { (name, value) ->
                    if (name ==
                        "content-security-policy"
                    ) {
                        value.replace("form-action 'self'", "form-action 'self' http://127.0.0.1:*")
                    } else {
                        value
                    }
                }
                ProviderAnswer(answer.status, relaxed, answer.body.toByteArray())
            }
        }

    private fun authorize(host: String, query: Map<String, String>): ProviderAnswer {
        val kind = when (query["identity_provider"]) {
            "TestApple" -> "apple"
            "TestGoogle" -> "google"
            else -> return plain(400, "unknown identity_provider")
        }
        val redirect = query["redirect_uri"].orEmpty()
        val challenge = query["code_challenge"].orEmpty()
        if (query["response_type"] != "code" || redirect.isEmpty() || challenge.isEmpty() || query["code_challenge_method"] != "S256") {
            return plain(400, "invalid authorize request")
        }
        val id = randomToken()
        pending[id] = Pending(kind, redirect, query["state"], challenge, query["client_id"].orEmpty())
        val providerQuery = form(
            "response_type" to "code",
            "client_id" to TEST_PROVIDER_CLIENT_ID,
            "redirect_uri" to "https://$host/oauth2/idpresponse",
            "state" to id,
            "scope" to "openid email",
        )
        return redirectTo("/$kind/authorize?$providerQuery")
    }

    private fun idpResponse(host: String, query: Map<String, String>): ProviderAnswer {
        val request = pending.remove(query["state"].orEmpty()) ?: return plain(400, "unknown state")
        val error = query["error"]
        if (error != null) return redirectApp(request, "error" to error, "error_description" to query["error_description"].orEmpty())
        // The provider's code is traded at the provider's token endpoint, in this process, as Cognito does over https.
        val kind = request.kind
        if (query["code"].isNullOrEmpty()) {
            return redirectApp(
                request,
                "error" to "invalid_request",
                "error_description" to "no provider code",
            )
        }
        val tokenBody = form(
            "grant_type" to "authorization_code",
            "code" to query["code"].orEmpty(),
            "redirect_uri" to "https://$host/oauth2/idpresponse",
            "client_id" to TEST_PROVIDER_CLIENT_ID,
        )
        val exchanged = provider.handle(
            HttpRequest(
                "POST",
                "/$kind/token",
                host,
                mapOf("content-type" to "application/x-www-form-urlencoded"),
                emptyMap(),
                tokenBody,
            ),
        )
        if (exchanged.status != 200) return redirectApp(request, "error" to "invalid_request", "error_description" to "token refused")
        val claims = FakeCognito.parse(
            String(Base64.getUrlDecoder().decode(FakeCognito.parse(exchanged.body).string("id_token").orEmpty().split('.')[1]), UTF_8),
        )
        val verified = (claims["email_verified"] as? JsonPrimitive)?.content == "true"
        // The trigger refuses a provider email that is not verified (CP-004/US-4.AC-5); the stand-in has no trigger, so it does so here.
        if (!verified) return redirectApp(request, "error" to "invalid_request", "error_description" to "email not verified")
        val prefix = if (kind == "apple") "TestApple_" else "TestGoogle_"
        val username = prefix + claims.string("sub").orEmpty()
        val user = state.user(username) ?: StandInUser(
            username,
            password = randomToken(),
            privacyVersion = null,
            email = claims.string("email") ?: username,
        ).also {
            it.confirmed = true
            state.add(it)
        }
        val code = randomToken()
        codes[code] = IssuedCode(user, request, clock.instant().plusSeconds(CODE_SECONDS))
        return redirectApp(request, "code" to code)
    }

    private fun token(form: Map<String, String>): ProviderAnswer {
        val issued = codes.remove(form["code"].orEmpty())
            ?: return json(400, buildJsonObject { put("error", JsonPrimitive("invalid_grant")) }.toString())
        val ok = issued.expiresAt.isAfter(clock.instant()) &&
            form["grant_type"] == "authorization_code" &&
            form["redirect_uri"] == issued.pending.redirectUri &&
            form["client_id"] == issued.pending.clientId &&
            challengeOf(form["code_verifier"].orEmpty()) == issued.pending.challenge
        if (!ok) return json(400, buildJsonObject { put("error", JsonPrimitive("invalid_grant")) }.toString())
        val result = tokens.authenticationResult(issued.user, state.newRefreshToken(issued.user.username))
        val body = buildJsonObject {
            put("id_token", result["IdToken"]!!)
            put("access_token", result["AccessToken"]!!)
            put("refresh_token", result["RefreshToken"]!!)
            put("expires_in", result["ExpiresIn"]!!)
            put("token_type", JsonPrimitive("Bearer"))
        }
        return json(200, body.toString())
    }

    private fun challengeOf(verifier: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(UTF_8)))

    private fun redirectApp(request: Pending, vararg parameters: Pair<String, String>): ProviderAnswer {
        val all = parameters.toList() + listOfNotNull(request.appState?.let { "state" to it })
        val separator = if ('?' in request.redirectUri) '&' else '?'
        return redirectTo(request.redirectUri + separator + form(*all.toTypedArray()))
    }

    private fun redirectTo(location: String) =
        ProviderAnswer(302, mapOf("location" to location, "cache-control" to "no-store") + CORS, ByteArray(0))

    private fun json(status: Int, body: String) =
        ProviderAnswer(status, mapOf("content-type" to "application/json", "cache-control" to "no-store") + CORS, body.toByteArray())

    private fun plain(status: Int, text: String) = ProviderAnswer(status, mapOf("content-type" to "text/plain") + CORS, text.toByteArray())

    private fun form(vararg pairs: Pair<String, String>) =
        pairs.joinToString("&") { (k, v) -> URLEncoder.encode(k, UTF_8) + "=" + URLEncoder.encode(v, UTF_8) }

    private fun randomToken(): String = ByteArray(24).also {
        random.nextBytes(it)
    }.let { Base64.getUrlEncoder().withoutPadding().encodeToString(it) }

    private companion object {
        const val CODE_SECONDS = 300L

        /** The web app runs on another origin (the web server's port) and calls the token endpoint from the browser. */
        val CORS = mapOf(
            "access-control-allow-origin" to "*",
            "access-control-allow-headers" to "*",
            "access-control-allow-methods" to "GET, POST, OPTIONS",
        )
    }
}
