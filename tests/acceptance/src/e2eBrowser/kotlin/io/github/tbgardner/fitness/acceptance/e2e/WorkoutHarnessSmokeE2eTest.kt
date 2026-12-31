package io.github.tbgardner.fitness.acceptance.e2e

import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole
import io.github.tbgardner.fitness.acceptance.e2e.support.WorkoutScreenText
import io.github.tbgardner.fitness.acceptance.e2e.support.closeHint
import io.github.tbgardner.fitness.acceptance.e2e.support.discardWorkout
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.goBack
import io.github.tbgardner.fitness.acceptance.e2e.support.openExercise
import io.github.tbgardner.fitness.acceptance.e2e.support.removeExercise
import io.github.tbgardner.fitness.acceptance.e2e.support.usePhoneWindow
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Smoke tests of the steps that PLAN-010/TASK-8 adds to the browser e2e harness (no case id): the window of 400 px, the closing of a
 * hint, and the steps that open a menu or a closed exercise first and go back. They assert no product behaviour of a case. The
 * account is a fixed one: nothing is signed up. The steps that depend on the new screen (the menu's "More", a card that says
 * "Collapsed", the icon "Back") do nothing on the screen of today, which this proves: the tests of today keep their way through it.
 */
class WorkoutHarnessSmokeE2eTest {
    @Test
    fun `smoke the browser harness opens a window of 400 px and the app shows its phone layout in it`() =
        e2eTest("workout-harness-smoke") { accounts, newVisitor ->
            val visitor = newVisitor("workout-harness-smoke")
            visitor.usePhoneWindow()
            assertEquals(400, (visitor.page.evaluate("window.innerWidth") as Number).toInt(), "the window is 400 px wide")

            val email = accounts.fixedEmail("smoke@example.com")
            visitor.logInAsFixed(accounts, email, "Lift2026")
            visitor.seeSignedIn()
            visitor.startNewWorkout()
            // Narrow window, phone layout: "Add exercise" is a button that opens the search (the wide layout has its list open)
            visitor.seeOffer(WorkoutTexts.ADD_EXERCISE)
            assertEquals(0, visitor.page.getByLabel(WorkoutTexts.SEARCH_EXERCISES).count(), "the exercise search is not open yet")
            visitor.screenshot("phone-window")
        }

    @Test
    fun `smoke the browser harness closes a hint with a click and does nothing when there is none`() =
        e2eTest("workout-harness-smoke") { accounts, newVisitor ->
            val visitor = newVisitor("workout-harness-smoke")
            val email = accounts.fixedEmail("smoke@example.com")
            visitor.logInAsFixed(accounts, email, "Lift2026")
            visitor.seeSignedIn()
            assertFalse(visitor.closeHint(), "no hint is shown on the screen of today")

            // The app has no hint yet: a button of the test's own, with the words of the first hint, is put next to the page's other
            // buttons (the web app's accessibility tree, which a button outside it does not join), on top of the screen. It goes
            // when the mouse clicks its place, as a hint's bubble does.
            val hint = WorkoutScreenText.HINTS.first()
            visitor.page.getByRole(AriaRole.BUTTON).first().evaluate(
                """(sibling, hint) => {
                  const bubble = document.createElement('button')
                  bubble.textContent = hint
                  bubble.style.cssText = 'position:fixed;left:20px;top:20px;width:300px;height:60px;z-index:2147483647'
                  const host = sibling.parentElement
                  let taken = false
                  // The web app draws on a canvas that gets the mouse: the click is read on the window, where the bubble's box is
                  window.addEventListener('click', event => {
                    const box = bubble.getBoundingClientRect()
                    const inside = event.clientX >= box.left && event.clientX <= box.right && event.clientY >= box.top && event.clientY <= box.bottom
                    if (inside) {
                      taken = true
                      bubble.remove()
                    }
                  }, true)
                  // The web app rebuilds its accessibility tree while the page settles and drops what it did not make: the bubble is
                  // put back until the click has taken it away.
                  new MutationObserver(() => {
                    if (!taken && !bubble.isConnected) (host.isConnected ? host : document.body).appendChild(bubble)
                  }).observe(sibling.getRootNode(), { childList: true, subtree: true })
                  host.appendChild(bubble)
                }""",
                hint,
            )
            assertTrue(visitor.closeHint(), "the hint is found and clicked")
            assertEquals(
                0,
                visitor.page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(hint)).count(),
                "the hint is gone",
            )
            assertFalse(visitor.closeHint(), "no hint is left")
            visitor.screenshot("hint-closed")
        }

    @Test
    fun `smoke the browser harness removes an exercise, discards a workout and goes back on the screen of today`() =
        e2eTest("workout-harness-smoke") { accounts, newVisitor ->
            val visitor = newVisitor("workout-harness-smoke")
            val email = accounts.fixedEmail("smoke@example.com")
            visitor.logInAsFixed(accounts, email, "Lift2026")
            visitor.seeSignedIn()
            val exercise = "Back Squat"
            visitor.startNewWorkout()
            visitor.openExerciseSearch()
            visitor.fill(WorkoutTexts.SEARCH_EXERCISES, exercise)
            visitor.choose(exercise)
            visitor.click(WorkoutTexts.addSet(exercise))
            visitor.fill(WorkoutTexts.reps(exercise, 1), "5")

            visitor.openExercise(exercise) // an open exercise stays as it is
            visitor.field(WorkoutTexts.reps(exercise, 1)).waitFor()

            // "Discard workout" asks first; "Cancel" is the way back of today (the icon "Back" has no place yet)
            visitor.discardWorkout()
            visitor.seeOffer("Cancel")
            visitor.screenshot("discard-asks")
            visitor.goBack()
            visitor.field(WorkoutTexts.reps(exercise, 1)).waitFor()

            visitor.removeExercise(exercise)
            visitor.page.getByLabel(WorkoutTexts.reps(exercise, 1)).waitFor(
                com.microsoft.playwright.Locator.WaitForOptions().setState(com.microsoft.playwright.options.WaitForSelectorState.DETACHED),
            )
            visitor.screenshot("exercise-removed")
        }
}
