package io.github.tbgardner.fitness.acceptance.e2eprod

import io.github.tbgardner.fitness.acceptance.e2eprod.standin.ProdStandIn
import io.github.tbgardner.fitness.acceptance.e2eprod.support.ProdAddresses
import io.github.tbgardner.fitness.acceptance.e2eprod.support.ProdDriver
import io.github.tbgardner.fitness.acceptance.e2eprod.support.StandInTarget
import io.github.tbgardner.fitness.acceptance.e2eprod.support.browserReachesStandIn
import io.github.tbgardner.fitness.acceptance.e2eprod.support.prodBrowser
import io.github.tbgardner.fitness.acceptance.e2eprod.support.servesWebApp
import io.github.tbgardner.fitness.acceptance.e2eprod.support.showsLoginScreen
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Smoke test of the e2e-prod harness in the new layout (PLAN-007/TASK-5, no case id), the way the home page's cases will run: the
 * stand-in serves the home page at `/` and `/about`, `/app` leads to `/app/` with its query, and the login screen is at `/app/` only.
 * It starts its own stand-in in the home-page layout, so it runs the same whatever layout the shared stand-in has. Read-only, no
 * account, no sign-in.
 */
class ProdHomeLayoutSmokeE2eProdTest {
    @Test
    fun `smoke the home layout serves the home page at the top and the login screen only under app`() {
        assumeTrue("only Chromium and Edge open the stand-in", browserReachesStandIn())
        ProdStandIn(ProdStandIn.Layout.HOME_PAGE).use { standIn ->
            val target = StandInTarget(standIn)
            val root = ProdDriver.get(ProdAddresses.WEB + "/", target)
            assertEquals(200, root.status, "the root is answered")
            assertTrue(
                !servesWebApp(root.body),
                "the home page is not taken for the web app, although it has a script and a Log in link",
            )
            val realIndex = java.io.File(System.getProperty("acceptance.repoRoot"), "app/src/wasmJsMain/resources/index.html").readText()
            assertTrue(servesWebApp(realIndex), "the real web app's index.html is recognised by its entry script")
            assertEquals(root.body, ProdDriver.get(ProdAddresses.ABOUT, target).body, "/about is the same page")
            assertEquals(root.body, ProdDriver.get(ProdAddresses.ABOUT + "/", target).body, "/about/ is the same page")

            val moved = ProdDriver.get(ProdAddresses.WEB + "/app?from=link", target)
            assertEquals(301, moved.status, "/app answers 301")
            assertEquals("https://fiare.app/app/?from=link", moved.location, "the redirect leads to /app/ with its query")

            assertTrue(showsLoginScreen(ProdDriver.get(ProdAddresses.APP, target).body), "/app/ is the web app's login screen")

            prodBrowser("prod-home-smoke", target) { page ->
                page.open(ProdAddresses.APP)
                assertTrue(page.seesLoginScreen(), "the login screen is shown at ${ProdAddresses.APP}")
                page.screenshot("login-screen")
                page.open(ProdAddresses.WEB)
                assertTrue(page.seesHeading(1), "the home page is shown at the root")
                page.screenshot("home-page")
            }
        }
    }
}
