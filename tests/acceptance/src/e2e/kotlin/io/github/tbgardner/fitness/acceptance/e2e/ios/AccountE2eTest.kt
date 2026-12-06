@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.e2e.ios

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * The words of the account-deletion screens that DES-001 §3.2 does not give: proposals (PLAN-001/TASK-25 Q-TASK-25-1). The ui level
 * and the other e2e levels have their own copies; one answer is applied to all of them.
 */
private object AccountTexts {
    const val PROFILE = "Profile" // DES-001 §3.2
    const val DELETE_ACCOUNT = "Delete account"
    const val CONFIRM_EMAIL_FIELD = "Confirm your email"
    const val CONFIRM_DELETION = "Confirm deletion"
}

/** Deleting the account (SPEC-001/US-3.AC-1), the full app on the iOS simulator against dev (TST-001 levels: e2e, nightly). */
class AccountE2eTest {
    private fun ComposeUiTest.waitForNode(what: String, matcher: SemanticsMatcher) {
        waitUntil(what, 10_000) { onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun ComposeUiTest.tap(label: String) {
        val control = (hasText(label) or hasContentDescription(label)) and hasClickAction()
        waitForNode("the control \"$label\" is shown", control)
        onNode(control).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.chooseGroup(selector: String, group: String) {
        tap(selector)
        onAllNodes(hasText(group.replaceFirstChar { it.uppercase() }) and hasClickAction()).onLast().performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.logWorkout(app: IosApp, exercise: String, reps: Int, weightKg: String, createFirst: Boolean) {
        app.press(WorkoutTexts.LOG_WORKOUT)
        app.press(WorkoutTexts.ADD_EXERCISE)
        if (createFirst) {
            app.press("Create exercise")
            app.type("Name", exercise)
            chooseGroup("Main muscle group", "shoulders")
            app.press("Save")
            val nameField = hasSetTextAction() and (hasText("Name") or hasContentDescription("Name"))
            waitUntil("the create form is closed", 10_000) { onAllNodes(nameField).fetchSemanticsNodes().isEmpty() }
        }
        app.typeInto(WorkoutTexts.SEARCH_EXERCISES, exercise)
        app.chooseResult(exercise)
        app.press(WorkoutTexts.addSet(exercise))
        app.typeInto(WorkoutTexts.reps(exercise, 1), reps.toString())
        app.typeInto(WorkoutTexts.weight(exercise, 1), weightKg)
        app.press(WorkoutTexts.SAVE_WORKOUT)
        app.see("Calendar")
    }

    private fun ComposeUiTest.dotsInside(isoDate: String, dot: String) = onAllNodes(
        hasContentDescription(WorkoutTexts.dayCell(isoDate)) and hasAnyDescendant(hasText(dot) or hasContentDescription(dot)),
        useUnmergedTree = true,
    ).fetchSemanticsNodes().size

    @Test
    fun tc_3_1_1_aConfirmedAccountDeletionLogsTheUserOutAndRemovesTheAccountWorkoutsAndCustomExercise() = runComposeUiTest {
        withAccount("user@example.com", "Lift2026") { account ->
            // Given a logged-in user with workouts and one custom exercise
            val app = IosApp(this)
            app.open()
            app.signUp(account.email, account.password)
            val firstCode = account.awaitNewestCode(null)
            app.enterCode(firstCode.code)
            app.assertLoggedIn()
            logWorkout(app, "Barbell Bench Press", 10, "60", createFirst = false)
            logWorkout(app, "Landmine Press", 8, "30", createFirst = true)
            val today = Clock.System.todayIn(TimeZone.currentSystemDefault()).toString()
            app.seeInside(WorkoutTexts.dayCell(today), WorkoutTexts.CHEST_DOT)
            app.screenshot("TC-3.1.1", "ios-before-deletion")

            // When they confirm account deletion
            tap(AccountTexts.PROFILE)
            tap(AccountTexts.DELETE_ACCOUNT)
            app.typeInto(AccountTexts.CONFIRM_EMAIL_FIELD, account.email)
            app.screenshot("TC-3.1.1", "ios-deletion-confirmation")
            tap(AccountTexts.CONFIRM_DELETION)

            // Then they are logged out
            app.assertLoginScreenShown()
            app.assertNotLoggedIn()
            app.screenshot("TC-3.1.1", "ios-logged-out")
            // and can't log in again
            app.logIn(account.email, account.password)
            app.assertLoginScreenShown()
            app.assertNotLoggedIn()
            account.assertStatus(AccountStatus.NONE, "the account no longer exists")

            // and their workouts and custom exercise can't be retrieved: signing up again with the same email gives an empty account
            app.signUp(account.email, account.password)
            app.enterCode(account.awaitNewestCode(firstCode).code)
            app.assertLoggedIn()
            app.see(WorkoutTexts.dayCell(today))
            assertEquals(0, dotsInside(today, WorkoutTexts.CHEST_DOT), "today shows no chest dot")
            app.press(WorkoutTexts.LOG_WORKOUT)
            app.press(WorkoutTexts.ADD_EXERCISE)
            app.typeInto(WorkoutTexts.SEARCH_EXERCISES, "Barbell Bench Press")
            waitForNode(
                "the picker has loaded: the catalogue exercise is listed",
                hasText("Barbell Bench Press") and !hasSetTextAction(),
            )
            app.typeInto(WorkoutTexts.SEARCH_EXERCISES, "Landmine Press")
            waitForIdle()
            assertEquals(
                0,
                onAllNodes(hasText("Landmine Press") and !hasSetTextAction()).fetchSemanticsNodes().size,
                "the custom exercise is not in the picker",
            )
            app.screenshot("TC-3.1.1", "ios-account-empty-after-deletion")
        }
    }
}
