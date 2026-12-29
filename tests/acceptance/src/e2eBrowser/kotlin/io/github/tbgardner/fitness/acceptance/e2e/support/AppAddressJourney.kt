package io.github.tbgardner.fitness.acceptance.e2e.support

import io.github.tbgardner.fitness.acceptance.DevStack
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/*
 * What the provider cases of PLAN-007/TASK-20 (TST-007 e2e; CP-007/US-5.AC-1, US-5.AC-2) check on the way back from the provider's page:
 * the visitor ends at the app address (ARCH-007 D-6), and the tab never went through the home page. "Not on the home page at any moment"
 * is read in the list of pages the tab went through and in what each one drew (TST-007 strategy).
 */

/** The key under which the web keeps the refresh token of a login (ARCH-007 §3.1, "The remembered login"). */
private const val STORED_REFRESH_TOKEN_KEY = "fitness.auth.refreshToken"

private fun String.withoutQueryAndFragment(): String = substringBefore('#').substringBefore('?').trimEnd('/')

/** The page is at the app address (the address of the app, with or without its closing slash). */
fun Visitor.assertAtAppAddress() {
    val app = DevStack.APP_URL.trimEnd('/')
    assertTrue(page.url().startsWith(app), "the page is at the app address $app, not at ${page.url()}")
}

/**
 * The home page was not shown at any moment: no page the tab went through is at the web address itself (the home page, "/"), and none
 * drew its button "Get started".
 */
fun Visitor.assertHomePageNeverShown() {
    val webAddress = DevStack.WEB_APP_URL.trimEnd('/')
    val pages = tab.pages()
    val atHome = pages.map { it.address }.filter { it.withoutQueryAndFragment() == webAddress }
    assertTrue(atHome.isEmpty(), "the tab went through the home page $atHome, on the way: ${pages.map { it.address }}")
    assertNeverDrew(HomeTexts.GET_STARTED, "the home page")
}

/** Nobody is logged in: the browser keeps no refresh token, and no signed-in screen is shown. */
fun Visitor.assertNobodyLoggedIn() {
    assertEquals(null, page.evaluate("localStorage.getItem('$STORED_REFRESH_TOKEN_KEY')"), "the browser keeps no login")
    assertNoNavigation()
}
