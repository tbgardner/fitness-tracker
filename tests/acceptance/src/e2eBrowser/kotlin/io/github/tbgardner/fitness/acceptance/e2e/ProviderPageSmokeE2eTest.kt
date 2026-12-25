package io.github.tbgardner.fitness.acceptance.e2e

import com.microsoft.playwright.Playwright
import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.acceptance.e2e.support.ProviderPage
import io.github.tbgardner.fitness.acceptance.e2e.support.launchSelectedBrowser
import io.github.tbgardner.fitness.acceptance.e2e.support.providerAccountSlot
import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper
import io.github.tbgardner.fitness.acceptance.helper.ProviderAccounts
import io.github.tbgardner.fitness.acceptance.helper.StandInProvider
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets.UTF_8
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration.Companion.minutes

/**
 * Smoke test of the provider sign-in harness at the e2e level (PLAN-004/TASK-9, no case id): without the app, a browser follows the
 * address that `beginProviderSignIn` builds (Cognito's authorize address with `identity_provider=TestGoogle`) to the stand-in's page,
 * fills it by its texts with a fixed account (the access code from the helper) and presses "Sign in", and arrives at the callback
 * address (the web app's root, ARCH-004 D-7) with a `code` and the `state` it sent. It asserts nothing of what the app adds.
 */
class ProviderPageSmokeE2eTest {
    @Test
    fun `smoke the provider page the browser follows the authorize address through the stand-in's page to the callback address`() =
        runBlocking {
            if (DevStack.AUTH_DOMAIN.isEmpty() || DevStack.WEB_APP_URL.isEmpty()) {
                fail("the dev stack has no AuthDomain or web address (acceptance.authDomain, acceptance.webAppUrl)")
            }
            val account = ProviderAccounts.returningGoogle // a fixed account, but one id per run slot (Q-TASK-9-3): it is a unit of the stand-in's count in its own slot
            val callback = DevStack.WEB_APP_URL.trimEnd('/') + "/"
            val state = randomToken()
            val verifier = randomToken()
            val challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(UTF_8)),
            )
            val address = "https://${DevStack.AUTH_DOMAIN}/oauth2/authorize?" + listOf(
                "response_type" to "code",
                "client_id" to DevStack.WEB_APP_CLIENT_ID,
                "redirect_uri" to callback,
                "scope" to "openid email aws.cognito.signin.user.admin",
                "identity_provider" to StandInProvider.GOOGLE.identityProvider,
                "state" to state,
                "code_challenge" to challenge,
                "code_challenge_method" to "S256",
            ).joinToString("&") { (k, v) -> URLEncoder.encode(k, UTF_8) + "=" + URLEncoder.encode(v, UTF_8) }

            val accessCode = AcceptanceHelper().testProviderAccessCode()
            Playwright.create().use { playwright ->
                val browser = launchSelectedBrowser(playwright)
                try {
                    val page = browser.newContext().newPage()
                    val provider = ProviderPage(page)
                    provider.watchCallback(callback)
                    val result = withTimeout(2.minutes) {
                        page.navigate(address)
                        provider.awaitShown(StandInProvider.GOOGLE)
                        evidence(page, "page")
                        provider.signIn(account.form(providerAccountSlot), accessCode)
                        provider.awaitCallback(callback)
                    }
                    evidence(page, "callback")
                    val query = URI(result).rawQuery.orEmpty().split('&').filter { it.isNotEmpty() }
                        .associate { it.substringBefore('=') to it.substringAfter('=', "") }
                    assertTrue(query["code"].orEmpty().isNotEmpty(), "the callback address has a code")
                    assertEquals(URLEncoder.encode(state, UTF_8), query["state"], "the callback address has the state that was sent")
                    assertTrue("error" !in query, "the callback address has no error")
                } finally {
                    browser.close()
                }
            }
        }

    private fun evidence(page: com.microsoft.playwright.Page, name: String) {
        val dir = File(System.getProperty("acceptance.artifactsDir") ?: "build/evidence", "provider-page-smoke").also { it.mkdirs() }
        page.screenshot(com.microsoft.playwright.Page.ScreenshotOptions().setPath(File(dir, "$name.png").toPath()))
    }

    private fun randomToken(): String = ByteArray(24).also { SecureRandom().nextBytes(it) }.let {
        Base64.getUrlEncoder().withoutPadding().encodeToString(it)
    }
}
