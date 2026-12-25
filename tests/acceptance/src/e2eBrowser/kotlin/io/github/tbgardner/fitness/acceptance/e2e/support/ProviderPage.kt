package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole
import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.acceptance.helper.ProviderSignInForm
import io.github.tbgardner.fitness.acceptance.helper.StandInProvider
import kotlin.test.fail
import io.github.tbgardner.fitness.acceptance.helper.TestProviderPageText as Text

/** The run slot of the fixed provider accounts (FLC-046): acceptance.accountSlot, or "web". */
val providerAccountSlot: String get() = DevStack.ACCOUNT_SLOT.ifEmpty { "web" }

/**
 * Drives the stand-in provider's page (ARCH-004 D-8, §3.2 "Test provider page") in a browser, the way a user does: by the page's
 * texts, never by an id. The access code is typed, never printed or kept. The e2e cases use it where a user presses "Continue with
 * Apple" or "Continue with Google" with the dev build's `testProviders` on.
 */
class ProviderPage(private val page: Page) {
    /** Waits until the page for [provider] is shown: its heading. */
    fun awaitShown(provider: StandInProvider) {
        page.getByRole(AriaRole.HEADING, Page.GetByRoleOptions().setName(Text.heading(provider))).waitFor()
    }

    private fun field(label: String): Locator = page.getByLabel(label, Page.GetByLabelOptions().setExact(true))

    private fun button(name: String): Locator = page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(name).setExact(true))

    /** Fills the page for [form] with [accessCode] and presses "Sign in". "Hide my email" exists on Apple's page only. */
    fun signIn(form: ProviderSignInForm, accessCode: String) {
        field(Text.ACCOUNT_ID).fill(form.accountId)
        field(Text.EMAIL).fill(form.email)
        field(Text.ACCESS_CODE).fill(accessCode)
        field(Text.EMAIL_IS_VERIFIED).setChecked(form.emailVerified)
        val hide = field(Text.HIDE_MY_EMAIL)
        if (hide.count() > 0) hide.setChecked(form.hideEmail) else check(!form.hideEmail) { "this page has no \"${Text.HIDE_MY_EMAIL}\"" }
        button(Text.SIGN_IN).click()
    }

    /** Presses "Cancel": the callback has `error=access_denied`. */
    fun cancel() = button(Text.CANCEL).click()

    /** Presses "Fail": the callback has a provider error. */
    fun fail() = button(Text.FAIL).click()

    /**
     * Waits until a redirect leads to the callback address that starts with [prefix] and returns that address, read from the
     * redirect's `Location` header (the last hop of the chain, which a page route would not see). The page the address opens is
     * not waited for, so an app that handles `?code=` on load cannot change what is returned.
     */
    fun awaitCallback(prefix: String): String {
        val deadline = System.currentTimeMillis() + CALLBACK_TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            callback.get()?.let { return it }
            page.waitForTimeout(POLL_MS)
        }
        fail("no redirect led to the callback address within ${CALLBACK_TIMEOUT_MS / 1000} s")
    }

    private val callback = java.util.concurrent.atomic.AtomicReference<String?>(null)

    /** Starts listening for the redirect to [prefix]. Call before the first navigation. */
    fun watchCallback(prefix: String) {
        page.onResponse { response ->
            val location = response.headers()["location"]
            if (location != null && location.startsWith(prefix)) callback.compareAndSet(null, location)
        }
    }

    private companion object {
        const val CALLBACK_TIMEOUT_MS = 60_000L
        const val POLL_MS = 100.0
    }
}
