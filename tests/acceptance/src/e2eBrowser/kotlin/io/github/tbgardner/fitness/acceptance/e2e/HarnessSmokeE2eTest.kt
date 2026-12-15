package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Proves the browser e2e harness of PLAN-002/TASK-3 on the first screen of the app (no case id): the window size, the tab title,
 * the signed-in check and a screenshot. It holds on the unchanged and on the restyled app.
 */
class HarnessSmokeE2eTest {
    @Test
    fun `harness smoke the browser opens the first screen at 1280 x 800 and the helpers work`() = e2eTest("harness-smoke") { _, newVisitor ->
        val visitor = newVisitor("harness-smoke")
        visitor.setWindowSize(1280, 800)
        visitor.seeLoginScreen()

        assertEquals(1280, visitor.page.evaluate("window.innerWidth"), "the window is 1280 px wide")
        assertEquals(800, visitor.page.evaluate("window.innerHeight"), "the window is 800 px high")
        assertTrue(visitor.tabTitle().isNotEmpty(), "the tab has a title")
        visitor.assertNotLoggedIn()
        visitor.screenshot("first-screen")
    }
}
