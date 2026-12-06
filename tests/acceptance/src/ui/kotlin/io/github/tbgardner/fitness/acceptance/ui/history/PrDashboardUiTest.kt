@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.history

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.FakeHistoryApi
import io.github.tbgardner.fitness.acceptance.ui.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.ui.support.assertNotShownText
import io.github.tbgardner.fitness.acceptance.ui.support.assertOrderedTopToBottom
import io.github.tbgardner.fitness.acceptance.ui.support.openScreen
import io.github.tbgardner.fitness.acceptance.ui.support.personalRecord
import io.github.tbgardner.fitness.acceptance.ui.support.pressControl
import io.github.tbgardner.fitness.acceptance.ui.support.startHistoryApp
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The PR dashboard (SPEC-001/US-9.AC-5), on the shared screens with the API faked (TST-001 levels: ui). */
class PrDashboardUiTest {
    @Test
    fun `tc_9_5_1 the dashboard lists exercises alphabetically and the legs filter keeps only legs exercises`() = runComposeUiTest {
        // Given PRs for Overhead Press, Back Squat and Leg Press
        val workoutId = "00000000-0000-4000-8000-000000000091"
        val api =
            FakeHistoryApi(
                records =
                mutableListOf(
                    personalRecord("Overhead Press", MuscleGroup.SHOULDERS, 5, 50.0, workoutId, "2027-03-03T08:00:00+02:00"),
                    personalRecord("Back Squat", MuscleGroup.LEGS, 5, 100.0, workoutId, "2027-03-03T08:00:00+02:00"),
                    personalRecord("Leg Press", MuscleGroup.LEGS, 10, 150.0, workoutId, "2027-03-03T08:00:00+02:00"),
                ),
            )
        startHistoryApp(api, Instant.parse("2027-03-10T16:00:00Z"))

        // When the dashboard opens
        openScreen(HistoryTexts.PRS)
        waitUntil("the dashboard lists the PRs", 5_000) {
            onAllNodes(hasText("Overhead Press"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }

        // Then the exercises are sorted alphabetically: Back Squat, Leg Press, Overhead Press
        assertOrderedTopToBottom(listOf("Back Squat", "Leg Press", "Overhead Press"))

        // When the legs filter is selected
        pressControl(HistoryTexts.filter(MuscleGroup.LEGS))

        // Then only Back Squat and Leg Press are listed, in that order
        assertOrderedTopToBottom(listOf("Back Squat", "Leg Press"))
        assertNotShownText("Overhead Press")
    }
}
