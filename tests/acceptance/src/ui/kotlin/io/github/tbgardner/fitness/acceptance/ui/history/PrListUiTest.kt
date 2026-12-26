@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.history

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.FakeHistoryApi
import io.github.tbgardner.fitness.acceptance.ui.support.FixedTime
import io.github.tbgardner.fitness.acceptance.ui.support.HistoryTexts
import io.github.tbgardner.fitness.acceptance.ui.support.openScreen
import io.github.tbgardner.fitness.acceptance.ui.support.personalRecord
import io.github.tbgardner.fitness.acceptance.ui.support.prRowTexts
import io.github.tbgardner.fitness.acceptance.ui.support.shown
import io.github.tbgardner.fitness.acceptance.ui.support.startHistoryApp
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * The PR dashboard with a bodyweight PR (CP-005/US-4.AC-10; TST-005 TC-4.10.1, level ui), on the shared screens with the API
 * faked and the clock at 2026-12-25 18:05 (implementing task: PLAN-005/TASK-24). The row of a PR with weight keeps the words of
 * the dashboard of CP-001/US-9.AC-1
 * ("<reps> × <weight> kg", "Score: <score>", "<day> <month name> <year>"); the row of a PR without weight is ARCH-005 §3.2's.
 */
class PrListUiTest {
    @Test
    fun `tst_005_tc_4_10_1 Back Squat shows weight, reps, score and date, Pull-Up only its reps and date`() = runComposeUiTest {
        // Given a user whose best Back Squat set is 5 × 105, of 2026-12-22, and whose only Pull-Up set is 12 reps with added
        // weight 0, of 2026-12-11
        val api = FakeHistoryApi(
            records = mutableListOf(
                personalRecord(
                    "Back Squat",
                    MuscleGroup.LEGS,
                    5,
                    105.0,
                    "00000000-0000-4000-8000-000000000a01",
                    "2026-12-22T08:00:00+02:00",
                ),
                personalRecord("Pull-Up", MuscleGroup.BACK, 12, 0.0, "00000000-0000-4000-8000-000000000a02", "2026-12-11T08:00:00+02:00"),
            ),
        )
        startHistoryApp(api, FixedTime.DRAFT_NOW)

        // When they open the PR dashboard
        openScreen(HistoryTexts.PRS)
        waitUntil("the dashboard lists both PRs", 5_000) { shown("Back Squat") && shown("Pull-Up") }

        // Then Back Squat shows 105 kg, 5 reps, the score 525 and 22 December 2026
        val squat = prRowTexts("Back Squat", next = "Pull-Up")
        assertTrue("5 × 105 kg" in squat, "Back Squat shows 5 reps of 105 kg: $squat")
        assertTrue("Score: 525" in squat, "Back Squat shows the score 525: $squat")
        assertTrue("22 December 2026" in squat, "Back Squat shows 22 December 2026: $squat")

        // Pull-Up shows "12 reps" and 11 December 2026, without a weight and a score
        val pullUp = prRowTexts("Pull-Up")
        assertTrue("12 reps" in pullUp, "Pull-Up shows \"12 reps\": $pullUp")
        assertTrue("11 December 2026" in pullUp, "Pull-Up shows 11 December 2026: $pullUp")
        assertTrue(pullUp.none { "kg" in it || "×" in it }, "Pull-Up shows no weight: $pullUp")
        assertTrue(pullUp.none { "Score" in it }, "Pull-Up shows no score: $pullUp")
    }
}
