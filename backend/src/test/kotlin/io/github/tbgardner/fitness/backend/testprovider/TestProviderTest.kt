package io.github.tbgardner.fitness.backend.testprovider

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets.UTF_8
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// PLAN-004/TASK-4: the stand-in's routes (ARCH-004 D-8) and what it logs.
class TestProviderTest {
    private val host = "abc123.lambda-url.eu-central-1.on.aws"
    private val accessCode = "Zx81KqLm92AbCd34EfGh56Ij"
    private val redirect = "https://auth.dev.fiare.app/oauth2/idpresponse"
    private val now = Instant.parse("2026-12-10T10:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val key = SigningKey.generate()
    private val store = FakeUsageStore()
    private val logs = mutableListOf<String>()
    private val provider = TestProvider({ ProviderSecret(accessCode, key) }, MonthlyUsage(store), clock) { logs += it }

    private fun get(path: String, query: Map<String, String> = emptyMap(), headers: Map<String, String> = emptyMap()) =
        provider.handle(HttpRequest("GET", path, host, headers, query, ""))

    private fun post(path: String, form: Map<String, String>, headers: Map<String, String> = emptyMap()) = provider.handle(
        HttpRequest(
            "POST",
            path,
            host,
            headers,
            emptyMap(),
            form.entries.joinToString("&") { (k, v) ->
                "$k=" +
                    URLEncoder.encode(v, UTF_8)
            },
        ),
    )

    private fun page(kind: String) = get(
        "/$kind/authorize",
        mapOf(
            "client_id" to TEST_PROVIDER_CLIENT_ID,
            "redirect_uri" to redirect,
            "state" to "st4te",
            "nonce" to "n0nce",
            "response_type" to "code",
        ),
    )

    private fun signIn(kind: String, id: String, email: String, extra: Map<String, String> = mapOf("verified" to "on")) = post(
        "/$kind/authorize",
        mapOf(
            "client_id" to TEST_PROVIDER_CLIENT_ID,
            "redirect_uri" to redirect,
            "state" to "st4te",
            "nonce" to "n0nce",
            "action" to "signin",
            "accountId" to id,
            "email" to email,
            "accessCode" to accessCode,
        ) + extra,
    )

    private fun location(response: HttpResponse): Map<String, String> {
        assertEquals(302, response.status)
        val location = response.headers.getValue("location")
        assertTrue(location.startsWith("$redirect?"))
        return TestProvider.parseForm(location.substringAfter('?'))
    }

    private fun json(response: HttpResponse): JsonObject = Json.parseToJsonElement(response.body).jsonObject

    private fun exchange(kind: String, code: String, secret: String = accessCode): HttpResponse = post(
        "/$kind/token",
        mapOf("grant_type" to "authorization_code", "code" to code, "redirect_uri" to redirect),
        mapOf("authorization" to "Basic " + Base64.getEncoder().encodeToString("$TEST_PROVIDER_CLIENT_ID:$secret".toByteArray())),
    )

    @Test
    fun discoveryNamesTheIssuerFromTheRequestHostAndTheEndpoints() {
        val doc = json(get("/apple/.well-known/openid-configuration"))
        assertEquals("https://$host/apple", doc.string("issuer"))
        assertEquals("https://$host/apple/authorize", doc.string("authorization_endpoint"))
        assertEquals("https://$host/apple/token", doc.string("token_endpoint"))
        assertEquals("https://$host/apple/userinfo", doc.string("userinfo_endpoint"))
        assertEquals("https://$host/apple/.well-known/jwks.json", doc.string("jwks_uri"))
        assertEquals("https://$host/google", json(get("/google/.well-known/openid-configuration")).string("issuer"))
    }

    @Test
    fun jwksHoldsThePublicKeyOnly() {
        val keys = json(get("/google/.well-known/jwks.json")).getValue("keys").jsonArray
        val jwk = keys.single().jsonObject
        assertEquals("RSA", jwk.string("kty"))
        assertEquals("RS256", jwk.string("alg"))
        assertEquals(key.keyId, jwk.string("kid"))
        assertNotNull(jwk.string("n"))
        assertNull(jwk["d"])
    }

    @Test
    fun theAuthorizePageHasTheTextsOfTheArchitecture() {
        val apple = page("apple").body
        val texts = listOf("Test sign-in with Apple", "Account id", "Email", "Access code", "Email is verified", "Hide my email")
        for (text in texts + listOf("Sign in", "Cancel", "Fail")) {
            assertContains(apple, text)
        }
        assertContains(apple, "name=\"verified\" checked")
        val google = page("google").body
        assertContains(google, "Test sign-in with Google")
        assertFalse(google.contains("Hide my email"))
    }

    // A browser checks form-action on the redirects that follow the form too, up to the app's callback (ARCH-004 D-7, FLC-073).
    @Test
    fun theAuthorizePageLetsItsFormGoToItselfHttpsAndTheAppsCallbackOnly() {
        val policy = page("google").headers.getValue("content-security-policy")
        val formAction = policy.split(';').map { it.trim() }.single { it.startsWith("form-action ") }
        assertEquals(setOf("'self'", "https:", "fiare:"), formAction.split(' ').drop(1).toSet())
    }

    @Test
    fun theAuthorizePageRefusesARedirectAddressThatIsNotCognitos() {
        val bad =
            get("/google/authorize", mapOf("client_id" to TEST_PROVIDER_CLIENT_ID, "redirect_uri" to "https://evil.example.com/steal"))
        assertEquals(400, bad.status)
        val http = get(
            "/google/authorize",
            mapOf(
                "client_id" to TEST_PROVIDER_CLIENT_ID,
                "redirect_uri" to "http://auth.dev.fiare.app/oauth2/idpresponse",
            ),
        )
        assertEquals(400, http.status)
    }

    @Test
    fun theAuthorizePageEscapesTheValuesItEchoes() {
        val response = get(
            "/google/authorize",
            mapOf(
                "client_id" to TEST_PROVIDER_CLIENT_ID,
                "redirect_uri" to redirect,
                "state" to "\"><script>x</script>",
            ),
        )
        assertFalse(response.body.contains("<script>"))
    }

    @Test
    fun aSignInReturnsACodeAndTheStateAndTheTokenEndpointTradesItForTokens() {
        val answer = location(signIn("google", "acct-1", "Lifter@Example.com"))
        assertEquals("st4te", answer["state"])
        val tokens = json(exchange("google", answer.getValue("code")))
        assertEquals("Bearer", tokens.string("token_type"))

        val id = assertNotNull(key.verify(tokens.string("id_token")!!))
        assertEquals("https://$host/google", id.string("iss"))
        assertEquals(TEST_PROVIDER_CLIENT_ID, id.string("aud"))
        assertEquals("acct-1", id.string("sub"))
        assertEquals("Lifter@Example.com", id.string("email"))
        assertEquals(JsonPrimitive(true), id["email_verified"])
        assertEquals("n0nce", id.string("nonce"))
        assertNull(id["is_private_email"])

        val info = json(get("/google/userinfo", headers = mapOf("authorization" to "Bearer " + tokens.string("access_token"))))
        assertEquals("acct-1", info.string("sub"))
        assertEquals("Lifter@Example.com", info.string("email"))
        assertEquals(JsonPrimitive(true), info["email_verified"])
        assertEquals(setOf("SEEN#TestGoogle_acct-1"), store.items.getValue("TESTPROVIDER#2026-12".removePrefix("TESTPROVIDER#")))
    }

    /** The claims of the ID token and the user-info answer of a sign-in. */
    private fun idTokenAndUserInfo(kind: String, id: String, extra: Map<String, String>): List<JsonObject> {
        val code = location(signIn(kind, id, "x@example.com", extra)).getValue("code")
        val tokens = json(exchange(kind, code))
        val info = get("/$kind/userinfo", headers = mapOf("authorization" to "Bearer " + tokens.string("access_token")))
        assertEquals(200, info.status)
        return listOf(assertNotNull(key.verify(tokens.string("id_token")!!)), json(info))
    }

    // The page has no such fields: only the page driver of the acceptance tests posts them (TST-004 TC-1.5.1, FLC-074).
    @Test
    fun aPostedNameAndPictureReachTheIdTokenAndTheUserInfoAnswerAndNoLogLine() {
        val name = "Test Provider"
        val picture = "https://photos.example.com/test-provider.png"
        for (kind in listOf("google", "apple")) {
            for (claims in idTokenAndUserInfo(kind, "acct-profile", mapOf("name" to "  $name ", "picture" to " $picture "))) {
                assertEquals(name, claims.string("name"))
                assertEquals(picture, claims.string("picture"))
            }
        }
        assertTrue(logs.isNotEmpty())
        for (line in logs) for (value in listOf(name, picture)) assertFalse(line.contains(value), "a log line holds $value: $line")
    }

    @Test
    fun aNameAndPictureThatAreNotPostedOrAreBlankAreLeftOut() {
        for (extra in listOf(emptyMap(), mapOf("name" to "", "picture" to "   "))) {
            for (claims in idTokenAndUserInfo("google", "acct-plain", extra)) {
                assertFalse("name" in claims)
                assertFalse("picture" in claims)
            }
        }
        // Each field stands on its own.
        for (claims in idTokenAndUserInfo("google", "acct-plain", mapOf("name" to "Test Provider"))) {
            assertEquals("Test Provider", claims.string("name"))
            assertFalse("picture" in claims)
        }
    }

    @Test
    fun aNameOrPictureLongerThan256CharactersIsRefusedAndCountsNothing() {
        for (field in listOf("name", "picture")) {
            val refused = signIn("google", "acct-long", "x@example.com", extra = mapOf(field to "a".repeat(257)))
            assertEquals(400, refused.status)
            assertContains(refused.body, "Sign-in refused")
        }
        assertTrue(store.items.isEmpty())
        for (field in listOf("name", "picture")) {
            assertEquals(302, signIn("google", "acct-long", "x@example.com", extra = mapOf(field to "a".repeat(256))).status)
        }
    }

    @Test
    fun discoveryNamesTheProfileScopeAndTheNameAndPictureClaims() {
        val doc = json(get("/google/.well-known/openid-configuration"))
        fun values(field: String) = doc.getValue(field).jsonArray.map { (it as JsonPrimitive).content }
        assertEquals(listOf("openid", "email", "profile"), values("scopes_supported"))
        assertTrue(values("claims_supported").containsAll(listOf("sub", "email", "email_verified", "name", "picture")))
    }

    @Test
    fun anUnverifiedEmailIsReportedUnverified() {
        val answer = location(signIn("google", "acct-2", "x@example.com", extra = emptyMap()))
        val id = key.verify(json(exchange("google", answer.getValue("code"))).string("id_token")!!)!!
        assertEquals(JsonPrimitive(false), id["email_verified"])
    }

    @Test
    fun hideMyEmailGivesAPrivateRelayAddressOnApple() {
        val answer = location(signIn("apple", "Apple-Acct.1", "real@example.com", extra = mapOf("hide" to "on")))
        val id = key.verify(json(exchange("apple", answer.getValue("code"))).string("id_token")!!)!!
        assertEquals("Apple-Acct.1@privaterelay.example.com", id.string("email"))
        assertEquals(JsonPrimitive(true), id["is_private_email"])
        assertEquals(JsonPrimitive(true), id["email_verified"])
        assertEquals(setOf("SEEN#TestApple_Apple-Acct.1"), store.items.getValue("2026-12"))
    }

    @Test
    fun cancelAndFailAnswerWithAProviderErrorAndCountNothing() {
        val base = mapOf("client_id" to TEST_PROVIDER_CLIENT_ID, "redirect_uri" to redirect, "state" to "st4te")
        val cancelled = location(post("/google/authorize", base + mapOf("action" to "cancel")))
        assertEquals("access_denied", cancelled["error"])
        assertEquals("st4te", cancelled["state"])
        val failed = location(post("/apple/authorize", base + mapOf("action" to "fail")))
        assertEquals("server_error", failed["error"])
        assertTrue(store.items.isEmpty())
    }

    @Test
    fun aWrongAccessCodeSignsNobodyInAndCountsNothing() {
        val response = post(
            "/google/authorize",
            mapOf(
                "client_id" to TEST_PROVIDER_CLIENT_ID,
                "redirect_uri" to redirect,
                "action" to "signin",
                "accountId" to "acct-3",
                "email" to "x@example.com",
                "accessCode" to "wrong",
            ),
        )
        assertEquals(403, response.status)
        assertNull(response.headers["location"])
        assertTrue(store.items.isEmpty())
    }

    @Test
    fun theTokenEndpointRefusesAWrongClientIdAWrongProviderAndAnotherRedirect() {
        val code = location(signIn("google", "acct-4", "x@example.com")).getValue("code")
        val wrongClient = "Basic " + Base64.getEncoder().encodeToString("other:anything".toByteArray())
        val form = mapOf("grant_type" to "authorization_code", "code" to code, "redirect_uri" to redirect)
        assertEquals(401, post("/google/token", form, mapOf("authorization" to wrongClient)).status)
        // The client secret is not the access code and is not checked.
        assertEquals(200, exchange("google", code, secret = "placeholder").status)
        assertEquals(400, exchange("apple", code).status)
        assertEquals(
            400,
            post(
                "/google/token",
                mapOf(
                    "grant_type" to "authorization_code",
                    "code" to code,
                    "redirect_uri" to "https://other.example.com/oauth2/idpresponse",
                    "client_id" to TEST_PROVIDER_CLIENT_ID,
                    "client_secret" to accessCode,
                ),
            ).status,
        )
        assertEquals(400, exchange("google", "not.a.code").status)
        // client_secret_post works too.
        assertEquals(
            200,
            post(
                "/google/token",
                mapOf(
                    "grant_type" to "authorization_code",
                    "code" to code,
                    "redirect_uri" to redirect,
                    "client_id" to TEST_PROVIDER_CLIENT_ID,
                    "client_secret" to accessCode,
                ),
            ).status,
        )
    }

    @Test
    fun anExpiredCodeIsRefused() {
        val code = location(signIn("google", "acct-5", "x@example.com")).getValue("code")
        val later =
            TestProvider({
                ProviderSecret(accessCode, key)
            }, MonthlyUsage(store), Clock.fixed(now.plusSeconds(CODE_SECONDS + 1), ZoneOffset.UTC)) { }
        val response = later.handle(
            HttpRequest(
                "POST",
                "/google/token",
                host,
                mapOf(
                    "authorization" to "Basic " + Base64.getEncoder().encodeToString("$TEST_PROVIDER_CLIENT_ID:$accessCode".toByteArray()),
                ),
                emptyMap(),
                "grant_type=authorization_code&code=$code&redirect_uri=" + URLEncoder.encode(redirect, UTF_8),
            ),
        )
        assertEquals(400, response.status)
    }

    @Test
    fun userInfoNeedsAnAccessTokenOfThisProvider() {
        assertEquals(401, get("/google/userinfo").status)
        val code = location(signIn("google", "acct-6", "x@example.com")).getValue("code")
        val access = json(exchange("google", code)).string("access_token")!!
        assertEquals(401, get("/apple/userinfo", headers = mapOf("authorization" to "Bearer $access")).status)
        // The ID token and the authorization code are not access tokens.
        assertEquals(401, get("/google/userinfo", headers = mapOf("authorization" to "Bearer $code")).status)
    }

    @Test
    fun theSignInThatWouldPassTheCapIsRefusedWithAnErrorPageAndALogLine() {
        for (i in 1..MONTHLY_USER_CAP) assertEquals(302, signIn("google", "user$i", "u$i@example.com").status)
        val refused = signIn("google", "user46", "u46@example.com")
        assertEquals(403, refused.status)
        assertNull(refused.headers["location"])
        assertContains(refused.body, "Sign-in refused")
        assertEquals(1, logs.count { it.startsWith(CAP_REACHED_LOG_MARKER) })
        assertEquals(MONTHLY_USER_CAP, store.items.getValue("2026-12").size)
        // A known account still signs in.
        assertEquals(302, signIn("google", "user1", "u1@example.com").status)
    }

    @Test
    fun noLogLineHoldsAnAccessCodeATokenACodeOrAnEmailAddress() {
        val code = location(signIn("apple", "acct-7", "private.person@example.com")).getValue("code")
        val tokens = json(exchange("apple", code))
        get("/apple/userinfo", headers = mapOf("authorization" to "Bearer " + tokens.string("access_token")))
        post("/apple/token", mapOf("grant_type" to "authorization_code", "code" to code, "client_id" to "wrong-client-value"))
        post(
            "/apple/authorize",
            mapOf(
                "client_id" to TEST_PROVIDER_CLIENT_ID,
                "redirect_uri" to redirect,
                "action" to "signin",
                "accountId" to "acct-8",
                "email" to "other.person@example.com",
                "accessCode" to "wrong-access-code",
            ),
        )
        for (i in 1..MONTHLY_USER_CAP) signIn("google", "cap$i", "cap$i@example.com")
        signIn("google", "over", "over@example.com")

        assertTrue(logs.isNotEmpty())
        val secrets =
            listOf(
                accessCode, "wrong-client-value", "wrong-access-code", code, tokens.string("access_token")!!, tokens.string("id_token")!!,
                "private.person", "other.person", "@example.com", "acct-7",
            )
        for (line in logs) for (secret in secrets) assertFalse(line.contains(secret), "a log line holds $secret: $line")
    }

    @Test
    fun aMalformedFormBodyIsABadRequest() {
        val response = provider.handle(HttpRequest("POST", "/google/token", host, emptyMap(), emptyMap(), "code=%zz"))
        assertEquals(400, response.status)
    }

    @Test
    fun theAccessCodeIsNotTheClientSecret() {
        val code = location(signIn("google", "acct-9", "x@example.com")).getValue("code")
        assertEquals(200, exchange("google", code, secret = "not-the-access-code").status)
    }

    @Test
    fun anUnknownProviderOrRouteIsNotFound() {
        assertEquals(404, get("/microsoft/authorize").status)
        assertEquals(404, get("/apple/nothing").status)
        assertEquals(404, get("/").status)
    }

    // The handler does not use its context.
    private val unusedContext: com.amazonaws.services.lambda.runtime.Context =
        java.lang.reflect.Proxy.newProxyInstance(
            javaClass.classLoader,
            arrayOf(com.amazonaws.services.lambda.runtime.Context::class.java),
        ) {
                _,
                _,
                _,
            ->
            null
        }
            as com.amazonaws.services.lambda.runtime.Context

    @Test
    fun theHandlerReadsAFunctionUrlEventAndWritesItsResponse() {
        val event = """{"version":"2.0","rawPath":"/google/.well-known/jwks.json","headers":{"Host":"$host"},
            "requestContext":{"domainName":"$host","http":{"method":"GET","path":"/google/.well-known/jwks.json"}},"isBase64Encoded":false}"""
        val request = parseEvent(event)
        assertEquals("GET", request.method)
        assertEquals(host, request.host)
        val out = java.io.ByteArrayOutputStream()
        TestProviderHandler { provider }.handleRequest(event.byteInputStream(), out, unusedContext)
        val response = Json.parseToJsonElement(out.toString()).jsonObject
        assertEquals(JsonPrimitive(200), response["statusCode"])
        assertContains(response.getValue("body").toString(), "keys")
    }

    @Test
    fun aFormBodyInBase64IsDecoded() {
        val body = Base64.getEncoder().encodeToString("a=1&b=%C3%A4".toByteArray())
        val request =
            parseEvent(
                """{"rawPath":"/x","body":"$body","isBase64Encoded":true,"requestContext":{"domainName":"h","http":{"method":"POST","path":"/x"}}}""",
            )
        assertEquals(mapOf("a" to "1", "b" to "ä"), TestProvider.parseForm(request.body))
        assertEquals("ä", URLDecoder.decode("%C3%A4", UTF_8))
    }
}
