package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.acceptance.DevStack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.secretsmanager.SecretsManagerClient
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets.UTF_8
import kotlin.test.fail

/** The stand-in's page buttons (ARCH-004 §3.2 "Test provider page"): "Sign in", "Cancel" and "Fail". */
enum class PageAction(val value: String) { SIGN_IN("signin"), CANCEL("cancel"), FAIL("fail") }

/**
 * What a tester types on the stand-in's page (ARCH-004 D-8): the account id, the email, "Email is verified" and, for Apple, "Hide my
 * email" (then the page returns `<id>@privaterelay.example.com`).
 */
data class StandInAccount(
    val accountId: String,
    val email: String,
    val emailVerified: Boolean = true,
    val hideEmail: Boolean = false,
    /** Claims a real provider would give besides the email (TC-1.5.1: "Test Provider" and a picture address); null sends none. */
    val name: String? = null,
    val picture: String? = null,
) {
    /** Never shows the email: CI logs are public (CP-004/NFR-2). */
    override fun toString(): String = "StandInAccount(accountId=$accountId)"
}

/** The stand-in refused the sign-in, or the redirects did not lead where the support code expects. Holds a status, never an address. */
class StandInException(message: String) : AssertionError(message)

/** The stand-in's access code, from its secret `fiare/dev/test-provider`, through the test role (ARCH-004 D-8). Never printed. */
object StandInAccessCode {
    private const val SECRET_NAME = "fiare/dev/test-provider"

    private val code: String by lazy {
        val client = SecretsManagerClient.builder().region(Region.of(DevStack.REGION)).build()
        client.use {
            val text = it.getSecretValue { r -> r.secretId(SECRET_NAME) }.secretString()
            Json.parseToJsonElement(text).jsonObject["accessCode"]?.jsonPrimitive?.content
                ?: fail("the stand-in's secret has no access code")
        }
    }

    fun read(): String = code
}

/**
 * Drives Cognito's redirects and the stand-in's page over HTTP, the way a browser does without one (TST-001 levels: integration;
 * ARCH-004 D-8): follows each redirect by hand with cookies kept, finds the page by its "Access code" field, submits its form like a
 * user does, and follows on to the callback address, which is the first redirect to an address that is not http(s).
 * Nothing it holds or throws shows a token, a code, the access code or an email.
 */
class StandInPageDriver {
    private val http: HttpClient =
        HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .cookieHandler(CookieManager(null, CookiePolicy.ACCEPT_ALL))
            .build()

    /** Opens [address], fills the page for [account], presses [action], and returns the callback address the redirects end in. */
    suspend fun drive(address: String, account: StandInAccount, action: PageAction = PageAction.SIGN_IN): String =
        withContext(Dispatchers.IO) {
            var next: URI = URI.create(address)
            var method = Method.Get
            repeat(MAX_HOPS) {
                val response = send(next, method)
                method = Method.Get
                val location = response.headers().firstValue("location").orElse(null)
                when {
                    response.statusCode() in 300..399 && location != null -> {
                        val target = next.resolve(location)
                        if (target.scheme != "http" && target.scheme != "https") return@withContext target.toString()
                        next = target
                    }
                    response.statusCode() == 200 && response.body().contains("name=\"accessCode\"") -> {
                        val (url, body) = form(next, response.body(), account, action)
                        val posted = send(url, Method.Post(body))
                        val target = posted.headers().firstValue("location").orElse(null)
                            ?: throw StandInException("the stand-in answered the page with status ${posted.statusCode()}, not a redirect")
                        val resolved = url.resolve(target)
                        if (resolved.scheme != "http" && resolved.scheme != "https") return@withContext resolved.toString()
                        next = resolved
                    }
                    else -> throw StandInException("the redirects ended with status ${response.statusCode()} before a callback")
                }
            }
            throw StandInException("more than $MAX_HOPS redirects before a callback")
        }

    private sealed interface Method {
        data object Get : Method

        data class Post(val body: String) : Method
    }

    private fun send(uri: URI, method: Method): HttpResponse<String> {
        val builder = HttpRequest.newBuilder(uri)
        when (method) {
            Method.Get -> builder.GET()
            is Method.Post -> builder.header(
                "Content-Type",
                "application/x-www-form-urlencoded",
            ).POST(HttpRequest.BodyPublishers.ofString(method.body))
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString())
    }

    /** The form's address and its body: the page's hidden fields, then the fields a user types, then the pressed button. */
    private fun form(page: URI, html: String, account: StandInAccount, action: PageAction): Pair<URI, String> {
        val formAction = FORM_ACTION.find(html)?.groupValues?.get(1) ?: throw StandInException("the page has no form")
        val fields = mutableListOf<Pair<String, String>>()
        HIDDEN.findAll(html).forEach { fields += it.groupValues[1] to unescape(it.groupValues[2]) }
        fields += "accountId" to account.accountId
        fields += "email" to account.email
        fields += "accessCode" to StandInAccessCode.read()
        if (account.emailVerified) fields += "verified" to "on"
        if (account.hideEmail) fields += "hide" to "on"
        account.name?.let { fields += "name" to it }
        account.picture?.let { fields += "picture" to it }
        fields += "action" to action.value
        val body = fields.joinToString("&") { (name, value) -> "${enc(name)}=${enc(value)}" }
        return page.resolve(unescape(formAction)) to body
    }

    private fun enc(text: String) = URLEncoder.encode(text, UTF_8)

    private fun unescape(text: String) =
        text.replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

    private companion object {
        const val MAX_HOPS = 20
        val FORM_ACTION = Regex("<form[^>]*action=\"([^\"]*)\"")
        val HIDDEN = Regex("<input type=\"hidden\" name=\"([^\"]*)\" value=\"([^\"]*)\"")
    }
}
