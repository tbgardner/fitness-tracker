package io.github.tbgardner.fitness.acceptance.e2e.android

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals

/**
 * A day's sets on the calendar and the drop set (CP-005/US-4.AC-3, US-5.AC-2, US-7.AC-1), the full app on the Android emulator
 * against dev (TST-005 level: e2e), on its real clock. A date of a case is moved to the same distance from the day of the run, so
 * that none is in the future (TST-005 test_data). Each test uses its own fixed account, which has no data (FLC-046).
 */
class DaysSetsE2eTest {
    @get:Rule
    val rule = createAppComposeRule()

    private data class SetToLog(val reps: Int, val weight: String, val drop: Boolean = false)

    private val workoutGroup = SemanticsMatcher("is the group \"Workout <HH:mm>\"") { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.matches(Regex("Workout \\d{2}:\\d{2}")) }
    }

    private fun logIn(app: AndroidApp, account: TestAccount) {
        app.open()
        app.assertLoginScreenShown()
        app.logIn(account.email, account.password)
        app.assertLoggedIn()
    }

    private fun logSets(app: AndroidApp, exercise: String, sets: List<SetToLog>, dateTime: String? = null, bodyweight: Boolean = false) {
        app.startNewWorkout()
        if (dateTime != null) app.typeInto(HistoryTexts.DATE_TIME, dateTime)
        app.press(WorkoutTexts.ADD_EXERCISE)
        app.typeInto(WorkoutTexts.SEARCH_EXERCISES, exercise)
        app.chooseResult(exercise)
        sets.forEachIndexed { index, set ->
            val n = index + 1
            app.press(WorkoutTexts.addSet(exercise))
            app.typeInto(WorkoutTexts.reps(exercise, n), set.reps.toString())
            app.typeInto(if (bodyweight) "$exercise set $n added weight (kg)" else WorkoutTexts.weight(exercise, n), set.weight)
            if (set.drop) {
                app.pressDrop(exercise, n)
                app.seeDropOn(exercise, n)
            }
        }
        app.saveWorkout()
    }

    private fun logOutAndIn(app: AndroidApp, account: TestAccount) {
        app.signOut()
        app.assertLoginScreenShown()
        app.logIn(account.email, account.password)
        app.see(HistoryTexts.CALENDAR)
    }

    private fun showMonthOf(isoDate: String) {
        val target = LocalDate.parse(isoDate)
        val now = LocalDate.now()
        repeat((now.year - target.year) * 12 + (now.monthValue - target.monthValue)) {
            rule.scrollToAndClick(hasContentDescriptionOrText(HistoryTexts.PREVIOUS_MONTH))
        }
    }

    private fun hasContentDescriptionOrText(label: String) = hasText(label) or hasContentDescription(label)

    /** The texts of the sets inside the selected day's workout (or inside [inside]), in the order shown. */
    private fun setTexts(inside: SemanticsMatcher): List<String> {
        val setText = Regex("""^\d+ (×\s*[\d.]+|reps?)$""")
        return rule.onAllNodes(inside, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.let { root ->
            val found = mutableListOf<String>()
            fun walk(node: androidx.compose.ui.semantics.SemanticsNode) {
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }.filter(setText::matches)
                    .forEach { found += it.replace(Regex("""\.0+$"""), "") }
                node.children.forEach(::walk)
            }
            walk(root)
            found
        }.orEmpty()
    }

    private fun seeSetsInOrder(inside: SemanticsMatcher, expected: List<String>) {
        rule.waitUntil("the sets $expected are shown in this order", 10_000) { setTexts(inside) == expected }
        assertEquals(expected, setTexts(inside), "the sets, in order")
    }

    @Test
    fun tst_005_tc_4_3_1_aPullUpOf6RepsWithAddedWeight10IsSavedAndShownAs6x10() {
        TestAccount.fixed("lifter@example.com", "Lift2026", "DaysSetsE2eTest.tc_4_3_1").use { account ->
            AndroidApp(rule).use { app ->
                // Given a new workout with Pull-Up
                logIn(app, account)

                // When the user enters 6 reps with added weight 10, and saves
                logSets(app, "Pull-Up", listOf(SetToLog(6, "10")), bodyweight = true)
                app.screenshot("TST-005_TC-4.3.1", "android-pull-up-saved")
                logOutAndIn(app, account)

                // Then the set is saved and shown as "6 × 10"
                app.selectDay(LocalDate.now().toString())
                seeSetsInOrder(workoutGroup, listOf("6 × 10"))
                app.screenshot("TST-005_TC-4.3.1", "android-pull-up-on-the-calendar")
            }
        }
    }

    private val dropSets = listOf(SetToLog(8, "60"), SetToLog(6, "40", drop = true), SetToLog(5, "30", drop = true))
    private val dropTexts = listOf("8 × 60", "6 × 40", "5 × 30")

    private fun savedDropSet(app: AndroidApp, account: TestAccount) {
        // Given Lat Pulldown with 8 × 60 and its drops 6 × 40 and 5 × 30, saved
        logIn(app, account)
        logSets(app, "Lat Pulldown", dropSets)
        logOutAndIn(app, account)
    }

    @Test
    fun tst_005_tc_5_2_1_theWorkoutOpenedAgainShowsOneDropSetOfThree() {
        TestAccount.fixed("lifter@example.com", "Lift2026", "DaysSetsE2eTest.tc_5_2_1_opened").use { account ->
            AndroidApp(rule).use { app ->
                savedDropSet(app, account)

                // When the user looks at the workout, opened again
                app.selectDay(LocalDate.now().toString())
                rule.scrollToAndClick(workoutGroup)
                val exercise = "Lat Pulldown"
                app.see(WorkoutTexts.reps(exercise, 3))

                // Then the three sets are shown together as a drop set, in the order 8 × 60, 6 × 40, 5 × 30
                app.seeDropOn(exercise, 2)
                app.seeDropOn(exercise, 3)
                // In the merged tree, as AndroidApp.typeInto: the label is a node inside the field, so only there the field has it.
                val fieldTexts = { label: String ->
                    rule.onAllNodes(hasSetTextAction() and (hasText(label) or hasContentDescription(label)))
                        .fetchSemanticsNodes().first().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
                }
                listOf(8 to "60", 6 to "40", 5 to "30").forEachIndexed { index, (reps, weight) ->
                    assertEquals(reps.toString(), fieldTexts(WorkoutTexts.reps(exercise, index + 1)), "set ${index + 1} reps")
                    assertEquals(weight, fieldTexts(WorkoutTexts.weight(exercise, index + 1)).removeSuffix(".0"), "set ${index + 1} weight")
                }
                app.screenshot("TC-5.2.1", "android-drop-set-opened-again")
            }
        }
    }

    @Test
    fun tst_005_tc_5_2_1_theSelectedDayShowsOneDropSetOfThree() {
        TestAccount.fixed("lifter@example.com", "Lift2026", "DaysSetsE2eTest.tc_5_2_1_day").use { account ->
            AndroidApp(rule).use { app ->
                savedDropSet(app, account)

                // When the user looks at its day, selected on the calendar
                app.selectDay(LocalDate.now().toString())

                // Then the three sets are shown together as a drop set, in the order 8 × 60, 6 × 40, 5 × 30
                app.seeDropSetOfSelectedDay()
                val dropGroup = hasContentDescription("Drop set")
                assertEquals(1, rule.onAllNodes(dropGroup, useUnmergedTree = true).fetchSemanticsNodes().size, "one drop set")
                seeSetsInOrder(dropGroup, dropTexts)
                app.screenshot("TC-5.2.1", "android-drop-set-on-the-calendar")
            }
        }
    }

    @Test
    fun tst_005_tc_7_1_1_onTheAndroidAppTheDayListsTheWorkoutWith1830BackSquatAndItsSets() {
        TestAccount.fixed("lifter@example.com", "Lift2026", "DaysSetsE2eTest.tc_7_1_1").use { account ->
            AndroidApp(rule).use { app ->
                // Given a workout of 2026-12-22 18:30 with Back Squat, 5 × 100 and 5 × 105, on the Android app
                // (the date moved to 3 days before the day of the run, the same distance as in the case)
                logIn(app, account)
                val day = LocalDate.now().minusDays(3).toString()
                logSets(app, "Back Squat", listOf(SetToLog(5, "100"), SetToLog(5, "105")), dateTime = HistoryTexts.dateTime(day, "18:30"))
                logOutAndIn(app, account)

                // When the user selects the day
                showMonthOf(day)
                app.selectDay(day)

                // Then the workout is listed with 18:30, Back Squat and the sets 5 × 100 and 5 × 105 in this order
                app.seeInside("Workout 18:30", "18:30")
                app.seeInside("Workout 18:30", "Back Squat")
                seeSetsInOrder(workoutGroup, listOf("5 × 100", "5 × 105"))
                app.screenshot("TC-7.1.1", "android-day-sets")
                // and it can be opened
                rule.scrollToAndClick(workoutGroup)
                app.see(WorkoutTexts.reps("Back Squat", 1))
                app.screenshot("TC-7.1.1", "android-day-workout-opened")
            }
        }
    }
}
