package io.github.tbgardner.fitness.backend.testprovider

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets.UTF_8
import java.security.MessageDigest
import java.time.Clock
import java.util.Base64

/** The client id the stand-in accepts; the identity providers `TestApple` and `TestGoogle` use it (ARCH-004 D-8). */
const val TEST_PROVIDER_CLIENT_ID = "fiare-test-provider"

/** How long an authorization code, an access token and an ID token last. */
const val CODE_SECONDS = 300L
const val TOKEN_SECONDS = 3600L

/** The path Cognito receives provider answers on; the only place the stand-in sends a browser to. */
const val COGNITO_REDIRECT_PATH = "/oauth2/idpresponse"

/** The address the account's hidden email gets, for Apple's "Hide my email" (ARCH-004 D-8). */
const val PRIVATE_RELAY_DOMAIN = "privaterelay.example.com"

/** Written to the log when the cap refuses a sign-in; the alarm of COMP-10 can look for it. */
const val CAP_REACHED_LOG_MARKER = "test provider: cap reached"

class HttpRequest(
    val method: String,
    val path: String,
    val host: String,
    /** Header names in lower case. */
    val headers: Map<String, String>,
    val query: Map<String, String>,
    val body: String,
)

class HttpResponse(val status: Int, val headers: Map<String, String>, val body: String)

/**
 * COMP-13, the stand-in provider (ARCH-004 D-8), dev only: an OpenID Connect provider for `TestApple` and `TestGoogle` with
 * discovery, JWKS, the authorize page, the token and the user-info endpoints. The addresses are `/apple/...` and `/google/...`;
 * the issuer is built from the host of the request, since a function URL's host is not known before it is created.
 *
 * The authorization code and the access token are signed, short-lived and self-contained (the stand-in's role can't read or
 * delete items), so a code could be used twice within its 5 minutes. The token endpoint checks the client id and the signed code, not
 * the client secret: a code can only be had from the page, behind the access code, so the secret would add nothing, and the access
 * code must never be given to Cognito, which shows an identity provider's client secret to anyone who may describe it (D-8). The
 * identity providers use any non-empty client secret, a placeholder that is not a secret.
 * Logs: the route and the outcome only, never an access code, a token, a code, an email address, a name or a picture.
 */
class TestProvider(
    private val secret: () -> ProviderSecret,
    private val usage: MonthlyUsage,
    private val clock: Clock,
    private val log: (String) -> Unit,
) {
    fun handle(request: HttpRequest): HttpResponse {
        val segments = request.path.trim('/').split('/')
        val kind = Kind.ofPath(segments.firstOrNull().orEmpty()) ?: return notFound()
        val route = segments.drop(1).joinToString("/")
        val method = request.method.uppercase()
        return try {
            route(kind, route, method, request)
        } catch (e: IllegalArgumentException) {
            // A malformed percent-escape in a form body.
            error400("The request is not valid.")
        }
    }

    private fun route(kind: Kind, route: String, method: String, request: HttpRequest): HttpResponse = when {
        route == ".well-known/openid-configuration" && method == "GET" -> discovery(kind, request)
        route == ".well-known/jwks.json" && method == "GET" -> json(
            200,
            buildJsonObject {
                put("keys", JsonArray(listOf(secret().signingKey.jwk())))
            },
        )
        route == "authorize" && method == "GET" -> authorizePage(kind, request)
        route == "authorize" && method == "POST" -> answer(kind, request)
        route == "token" && method == "POST" -> token(kind, request)
        route == "userinfo" && (method == "GET" || method == "POST") -> userInfo(kind, request)
        else -> notFound()
    }

    private fun issuer(kind: Kind, request: HttpRequest) = "https://${request.host}/${kind.path}"

    private fun discovery(kind: Kind, request: HttpRequest): HttpResponse {
        val issuer = issuer(kind, request)
        fun strings(vararg values: String) = JsonArray(values.map { JsonPrimitive(it) })
        return json(
            200,
            buildJsonObject {
                put("issuer", JsonPrimitive(issuer))
                put("authorization_endpoint", JsonPrimitive("$issuer/authorize"))
                put("token_endpoint", JsonPrimitive("$issuer/token"))
                put("userinfo_endpoint", JsonPrimitive("$issuer/userinfo"))
                put("jwks_uri", JsonPrimitive("$issuer/.well-known/jwks.json"))
                put("response_types_supported", strings("code"))
                put("subject_types_supported", strings("public"))
                put("id_token_signing_alg_values_supported", strings("RS256"))
                put("scopes_supported", strings("openid", "email", "profile"))
                put("token_endpoint_auth_methods_supported", strings("client_secret_basic", "client_secret_post"))
                put(
                    "claims_supported",
                    strings("sub", "email", "email_verified", "iss", "aud", "exp", "iat", "nonce", "name", "picture"),
                )
            },
        )
    }

    // ---- authorize

    private fun authorizePage(kind: Kind, request: HttpRequest): HttpResponse {
        val authorize = authorizeRequest(request.query) ?: return error400("The sign-in request is not valid.")
        log("test provider: ${kind.path} authorize page shown")
        return html(200, renderAuthorizePage(kind, authorize))
    }

    private fun authorizeRequest(fields: Map<String, String>): AuthorizeRequest? {
        val redirect = fields["redirect_uri"] ?: return null
        if (fields["client_id"] != TEST_PROVIDER_CLIENT_ID || !isCognitoRedirect(redirect)) return null
        return AuthorizeRequest(TEST_PROVIDER_CLIENT_ID, redirect, fields["state"], fields["nonce"]?.takeIf { it.isNotEmpty() })
    }

    /** Only an https address whose path is Cognito's, so the stand-in never sends a browser anywhere else. */
    private fun isCognitoRedirect(uri: String): Boolean = try {
        val parsed = java.net.URI(uri)
        parsed.scheme == "https" &&
            !parsed.host.isNullOrEmpty() &&
            parsed.path == COGNITO_REDIRECT_PATH &&
            parsed.query == null &&
            parsed.fragment == null
    } catch (e: Exception) {
        false
    }

    private fun answer(kind: Kind, request: HttpRequest): HttpResponse {
        val form = parseForm(request.body)
        val authorize = authorizeRequest(form) ?: return error400("The sign-in request is not valid.")
        val action = form["action"]
        // Cancel and Fail issue no id and count nothing (ARCH-004 D-8), so they need no access code.
        if (action == "cancel") {
            log("test provider: ${kind.path} cancelled")
            return redirect(authorize, "error" to "access_denied", "error_description" to "Cancelled in the test provider")
        }
        if (action == "fail") {
            log("test provider: ${kind.path} failed on purpose")
            return redirect(authorize, "error" to "server_error", "error_description" to "Failed in the test provider")
        }
        if (action != "signin") return error400("The sign-in request is not valid.")
        val provider = secret()
        if (!sameText(form["accessCode"].orEmpty(), provider.accessCode)) {
            log("test provider: ${kind.path} sign-in refused, wrong access code")
            return html(403, messagePage("Sign-in refused", "The access code is not right."))
        }
        val accountId = form["accountId"].orEmpty().trim()
        val email = form["email"].orEmpty().trim()
        val profile = postedProfile(form)
        if (!ACCOUNT_ID.matches(accountId) ||
            !EMAIL.matches(email) ||
            email.length > 254 ||
            profile.values.any { it.length > PROFILE_MAX_LENGTH }
        ) {
            return html(
                400,
                messagePage(
                    "Sign-in refused",
                    "Give an account id of letters, digits, dot, dash and underscore (up to 64), and an email address.",
                ),
            )
        }
        val now = clock.instant()
        when (val admission = usage.admit(kind.userNamePrefix + accountId, now)) {
            is Admission.Refused -> {
                log(
                    "$CAP_REACHED_LOG_MARKER: ${USAGE_MONTH.format(
                        now,
                    )} has ${admission.count} billed users, the cap is $MONTHLY_USER_CAP; sign-in refused",
                )
                return html(403, messagePage("Sign-in refused", "This month's cap of billed test users is reached. Nothing was signed in."))
            }
            is Admission.Allowed -> log("test provider: ${kind.path} sign-in allowed${if (admission.counted) ", counted" else ""}")
        }
        val hide = kind == Kind.APPLE && form.containsKey("hide")
        val shownEmail = if (hide) "$accountId@$PRIVATE_RELAY_DOMAIN" else email
        // Apple's relay addresses are always verified.
        val verified = hide || form.containsKey("verified")
        val code = provider.signingKey.sign(
            buildJsonObject {
                put("use", JsonPrimitive("code"))
                put("provider", JsonPrimitive(kind.path))
                put("sub", JsonPrimitive(accountId))
                put("email", JsonPrimitive(shownEmail))
                put("email_verified", JsonPrimitive(verified))
                put("private", JsonPrimitive(hide))
                profile.forEach { (name, value) -> put(name, JsonPrimitive(value)) }
                put("redirect_uri", JsonPrimitive(authorize.redirectUri))
                authorize.nonce?.let { put("nonce", JsonPrimitive(it)) }
                put("exp", JsonPrimitive(clock.instant().epochSecond + CODE_SECONDS))
            },
        )
        return redirect(authorize, "code" to code)
    }

    private fun redirect(authorize: AuthorizeRequest, vararg parameters: Pair<String, String>): HttpResponse {
        val all = parameters.toList() + listOfNotNull(authorize.state?.let { "state" to it })
        val query = all.joinToString("&") { (name, value) -> "$name=" + URLEncoder.encode(value, UTF_8) }
        return HttpResponse(302, mapOf("location" to "${authorize.redirectUri}?$query", "cache-control" to "no-store"), "")
    }

    // ---- token and user info

    private fun token(kind: Kind, request: HttpRequest): HttpResponse {
        val form = parseForm(request.body)
        val provider = secret()
        val clientId = clientId(request, form)
        if (clientId != TEST_PROVIDER_CLIENT_ID) {
            log("test provider: ${kind.path} token refused, client not accepted")
            return json(401, error("invalid_client"))
        }
        val claims = if (form["grant_type"] == "authorization_code") provider.signingKey.verify(form["code"].orEmpty()) else null
        val now = clock.instant().epochSecond
        if (claims == null ||
            claims.string("use") != "code" ||
            claims.string("provider") != kind.path ||
            (claims.long("exp") ?: 0) < now ||
            claims.string("redirect_uri") != form["redirect_uri"]
        ) {
            log("test provider: ${kind.path} token refused, code not accepted")
            return json(400, error("invalid_grant"))
        }
        val issuer = issuer(kind, request)
        val email = claims.string("email")!!
        val verified = (claims["email_verified"] as? JsonPrimitive)?.content == "true"
        val sub = claims.string("sub")!!
        val idToken = provider.signingKey.sign(
            buildJsonObject {
                put("iss", JsonPrimitive(issuer))
                put("aud", JsonPrimitive(TEST_PROVIDER_CLIENT_ID))
                put("sub", JsonPrimitive(sub))
                put("iat", JsonPrimitive(now))
                put("exp", JsonPrimitive(now + TOKEN_SECONDS))
                claims.string("nonce")?.let { put("nonce", JsonPrimitive(it)) }
                put("email", JsonPrimitive(email))
                put("email_verified", JsonPrimitive(verified))
                if (kind == Kind.APPLE &&
                    (claims["private"] as? JsonPrimitive)?.content == "true"
                ) {
                    put("is_private_email", JsonPrimitive(true))
                }
                profileClaims(claims).forEach { (name, value) -> put(name, value) }
            },
        )
        val accessToken = provider.signingKey.sign(
            buildJsonObject {
                put("use", JsonPrimitive("access"))
                put("provider", JsonPrimitive(kind.path))
                put("sub", JsonPrimitive(sub))
                put("email", JsonPrimitive(email))
                put("email_verified", JsonPrimitive(verified))
                profileClaims(claims).forEach { (name, value) -> put(name, value) }
                put("exp", JsonPrimitive(now + TOKEN_SECONDS))
            },
        )
        log("test provider: ${kind.path} token issued")
        return json(
            200,
            buildJsonObject {
                put("access_token", JsonPrimitive(accessToken))
                put("id_token", JsonPrimitive(idToken))
                put("token_type", JsonPrimitive("Bearer"))
                put("expires_in", JsonPrimitive(TOKEN_SECONDS))
            },
        )
    }

    /** The client id from the Basic header, or from the form (`client_secret_post`). */
    private fun clientId(request: HttpRequest, form: Map<String, String>): String {
        val header = request.headers["authorization"]
        if (header != null && header.startsWith("Basic ", ignoreCase = true)) {
            val decoded = try {
                String(Base64.getDecoder().decode(header.substring(6).trim()), UTF_8)
            } catch (e: IllegalArgumentException) {
                ""
            }
            return URLDecoder.decode(decoded.substringBefore(':'), UTF_8)
        }
        return form["client_id"].orEmpty()
    }

    private fun userInfo(kind: Kind, request: HttpRequest): HttpResponse {
        val header = request.headers["authorization"].orEmpty()
        val token = if (header.startsWith("Bearer ", ignoreCase = true)) header.substring(7).trim() else ""
        val claims = secret().signingKey.verify(token)
        if (claims == null ||
            claims.string("use") != "access" ||
            claims.string("provider") != kind.path ||
            (claims.long("exp") ?: 0) < clock.instant().epochSecond
        ) {
            log("test provider: ${kind.path} user info refused")
            return HttpResponse(
                401,
                jsonHeaders + ("www-authenticate" to "Bearer error=\"invalid_token\""),
                error("invalid_token").toString(),
            )
        }
        return json(
            200,
            buildJsonObject {
                put("sub", claims["sub"]!!)
                put("email", claims["email"]!!)
                put("email_verified", claims["email_verified"]!!)
                profileClaims(claims).forEach { (name, value) -> put(name, value) }
            },
        )
    }

    // ---- helpers

    /** The optional name and picture of a sign-in, trimmed, without an empty one. The page has no field for them; a test posts them. */
    private fun postedProfile(form: Map<String, String>): Map<String, String> =
        PROFILE_CLAIMS.associateWith { form[it].orEmpty().trim() }.filterValues { it.isNotEmpty() }

    /** The name and the picture that a signed code or an access token holds. */
    private fun profileClaims(claims: JsonObject): Map<String, JsonElement> = claims.filterKeys { it in PROFILE_CLAIMS }

    private fun error(code: String): JsonObject = buildJsonObject { put("error", JsonPrimitive(code)) }

    private val jsonHeaders = mapOf("content-type" to "application/json", "cache-control" to "no-store")

    private fun json(status: Int, body: JsonObject) = HttpResponse(status, jsonHeaders, body.toString())

    private fun html(status: Int, body: String) = HttpResponse(
        status,
        mapOf(
            "content-type" to "text/html; charset=utf-8",
            "cache-control" to "no-store",
            "content-security-policy" to
                "default-src 'none'; style-src 'unsafe-inline'; form-action 'self' https: fiare:; frame-ancestors 'none'",
            "x-content-type-options" to "nosniff",
        ),
        body,
    )

    private fun error400(text: String) = html(400, messagePage("Bad request", text))

    private fun notFound() = html(404, messagePage("Not found", "There is nothing here."))

    private fun sameText(a: String, b: String) = MessageDigest.isEqual(a.toByteArray(UTF_8), b.toByteArray(UTF_8))

    companion object {
        private val ACCOUNT_ID = Regex("[A-Za-z0-9._-]{1,64}")
        private val EMAIL = Regex("[^@\\s]+@[^@\\s]+")
        private val PROFILE_CLAIMS = listOf("name", "picture")
        private const val PROFILE_MAX_LENGTH = 256

        fun parseForm(body: String): Map<String, String> = if (body.isEmpty()) {
            emptyMap()
        } else {
            body.split('&').filter { it.isNotEmpty() }.associate { pair ->
                val name = pair.substringBefore('=')
                URLDecoder.decode(name, UTF_8) to URLDecoder.decode(pair.substringAfter('=', ""), UTF_8)
            }
        }
    }
}
