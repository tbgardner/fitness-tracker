package io.github.tbgardner.fitness.acceptance.helper.server.standin

import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets.UTF_8
import java.security.MessageDigest
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The local stand-in of Cognito's sign-in address and of the provider page (PLAN-004/TASK-9). */
class ProviderStandInTest {
    private val standIn = ProviderStandIn(StandInState(), TokenIssuer())
    private val host = "127.0.0.1:47621"
    private val verifier = "a-verifier-of-enough-length-for-the-test-0123456789"
    private val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
        MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()),
    )

    private fun enc(text: String) = URLEncoder.encode(text, UTF_8)

    private fun authorizeQuery(provider: String) = "response_type=code&client_id=c&redirect_uri=${enc("http://127.0.0.1:1/")}" +
        "&identity_provider=$provider&state=app-state&code_challenge=$challenge&code_challenge_method=S256"

    /** Opens the authorize address and the provider page's address it redirects to; returns the form fields of the page. */
    private fun page(provider: String): Map<String, String> {
        val redirect = standIn.handle("GET", "/oauth2/authorize", host, emptyMap(), authorizeQuery(provider), "")
        assertEquals(302, redirect.status)
        val next = URI(redirect.headers.getValue("location"))
        val shown = standIn.handle("GET", next.path, host, emptyMap(), next.rawQuery, "")
        assertEquals(200, shown.status)
        val html = String(shown.body)
        assertTrue("Test sign-in with ${provider.removePrefix("Test")}" in html, "the page's heading")
        assertTrue("form-action 'self' http://127.0.0.1:* https: fiare:" in shown.headers.getValue("content-security-policy"))
        return Regex("<input type=\"hidden\" name=\"([^\"]*)\" value=\"([^\"]*)\"").findAll(html)
            .associate { it.groupValues[1] to it.groupValues[2].replace("&amp;", "&") } + ("path" to next.path)
    }

    private fun submit(
        fields: Map<String, String>,
        action: String,
        email: String = "a@example.com",
        verified: Boolean = true,
    ): ProviderAnswer {
        val body = (
            fields - "path" +
                mapOf("accountId" to "acc-1", "email" to email, "accessCode" to standIn.accessCode, "action" to action) +
                if (verified) mapOf("verified" to "on") else emptyMap()
            ).entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }
        return standIn.handle("POST", fields.getValue("path"), host, emptyMap(), "", body)
    }

    private fun follow(answer: ProviderAnswer): ProviderAnswer {
        val location = URI(answer.headers.getValue("location"))
        return standIn.handle("GET", location.path, host, emptyMap(), location.rawQuery.orEmpty(), "")
    }

    private fun params(answer: ProviderAnswer) = URI(answer.headers.getValue("location")).rawQuery.split('&').associate {
        it.substringBefore('=') to
            it.substringAfter('=')
    }

    @Test
    fun `the sign-in through the page ends at the app's callback with a code that the token endpoint trades`() {
        val callback = follow(submit(page("TestGoogle"), "signin"))
        val query = params(callback)
        assertEquals("app-state", query["state"])
        val code = assertNotNull(query["code"])
        val token = standIn.handle(
            "POST",
            "/oauth2/token",
            host,
            emptyMap(),
            "",
            "grant_type=authorization_code&code=$code&client_id=c&redirect_uri=${enc("http://127.0.0.1:1/")}&code_verifier=$verifier",
        )
        assertEquals(200, token.status)
        assertTrue("access_token" in String(token.body) && "id_token" in String(token.body))
        val again = standIn.handle("POST", "/oauth2/token", host, emptyMap(), "", "grant_type=authorization_code&code=$code")
        assertEquals(400, again.status, "a code is used once")
    }

    @Test
    fun `a wrong verifier is refused`() {
        val code = assertNotNull(params(follow(submit(page("TestApple"), "signin")))["code"])
        val token = standIn.handle(
            "POST",
            "/oauth2/token",
            host,
            emptyMap(),
            "",
            "grant_type=authorization_code&code=$code&client_id=c&redirect_uri=${enc("http://127.0.0.1:1/")}&code_verifier=wrong",
        )
        assertEquals(400, token.status)
    }

    @Test
    fun `cancel and fail give a callback with an error and the state`() {
        assertEquals("access_denied", params(follow(submit(page("TestGoogle"), "cancel")))["error"])
        val failed = params(follow(submit(page("TestApple"), "fail")))
        assertEquals("server_error", failed["error"])
        assertEquals("app-state", failed["state"])
    }

    @Test
    fun `an email that is not verified is refused like the trigger refuses it`() {
        val query = params(follow(submit(page("TestGoogle"), "signin", verified = false)))
        assertEquals("invalid_request", query["error"])
        assertEquals(null, query["code"])
    }

    @Test
    fun `an unknown identity provider is refused`() {
        assertEquals(400, standIn.handle("GET", "/oauth2/authorize", host, emptyMap(), authorizeQuery("Other"), "").status)
    }
}
