package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Smoke test of the browser e2e harness (PLAN-002/TASK-3, no case id): the browser at 1280 × 800, the tab title read, the
 * signed-in check, and a screenshot. It proves the level reaches the app; it asserts no product behaviour of a case.
 */
class HarnessSmokeE2eTest {
    @Test
    fun `smoke the browser harness sets the window size, reads the tab title, checks signed in and saves a screenshot`() =
        e2eTest("harness-smoke") { accounts, newVisitor ->
            val visitor = newVisitor("harness-smoke")

            visitor.setWindowSize(1280, 800)
            val size = checkNotNull(visitor.page.viewportSize()) { "no window size" }
            assertEquals(1280 to 800, size.width to size.height, "the window size")
            assertTrue(visitor.tabTitle().isNotBlank(), "the tab title is read")

            val email = accounts.fixedEmail("smoke@example.com")
            visitor.logInAsFixed(accounts, email, "Lift2026")
            visitor.seeSignedIn()
            visitor.screenshot("signed-in")
            visitor.signOut()
            visitor.seeNotSignedIn()
        }

    /** The web app is an empty page without WebGL: this test says so, and why, not 60 tests that run out of time (FLC-165). */
    @Test
    fun `smoke the browser draws with WebGL`() = e2eTest("webgl-smoke") { _, newVisitor ->
        val problem = newVisitor("webgl-smoke").page.evaluate(
            """() => {
                const canvas = document.createElement('canvas');
                let reason = 'no reason given';
                canvas.addEventListener('webglcontextcreationerror', e => { reason = e.statusMessage || reason; });
                return canvas.getContext('webgl2') || canvas.getContext('webgl') ? '' : reason;
            }""",
        )
        assertEquals("", problem, "the browser gives no WebGL")
    }
}
