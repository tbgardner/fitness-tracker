package io.github.tbgardner.fitness.app.prs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.auth.rememberNoticeReport
import io.github.tbgardner.fitness.app.calendar.MONTH_NAMES
import io.github.tbgardner.fitness.app.exercises.MuscleGroupFilters
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_network
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.ui.Card
import io.github.tbgardner.fitness.app.ui.ErrorCard
import io.github.tbgardner.fitness.app.ui.Line
import io.github.tbgardner.fitness.app.ui.MuscleGroupDot
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.SkeletonBlock
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.PersonalRecordDto
import io.github.tbgardner.fitness.shared.calculation.setText
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import org.jetbrains.compose.resources.StringResource
import kotlin.coroutines.cancellation.CancellationException

/**
 * The PRs to list (SPEC-001/US-9.AC-5): those whose exercise's main muscle group is [group] (all when null), sorted
 * alphabetically by exercise name, ignoring letter case.
 */
internal fun prsToShow(records: List<PersonalRecordDto>, group: MuscleGroup?): List<PersonalRecordDto> =
    records.filter { group == null || it.mainMuscleGroup == group }.sortedBy { it.exerciseName.lowercase() }

/** A number without a needless ".0": 100.0 shows as "100", 62.5 as "62.5". */
internal fun plainNumber(value: Double): String = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

/**
 * The PR dashboard (SPEC-001/US-9, listPersonalRecords): one row per exercise with its PR set's weight, reps, score and
 * workout date, sorted alphabetically and filtered by main muscle group (US-9.AC-5). It is read afresh each time it is shown
 * (US-9.AC-4).
 */
@Composable
internal fun PrDashboardScreen(apiClient: FitnessApiClient) {
    var records by remember { mutableStateOf<List<PersonalRecordDto>?>(null) }
    var failure by remember { mutableStateOf<StringResource?>(null) }
    var group by remember { mutableStateOf<MuscleGroup?>(null) }

    val noticeRequired = rememberNoticeReport()
    LaunchedEffect(apiClient) {
        failure = null
        try {
            records = apiClient.listPersonalRecords()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            noticeRequired(e)
            failure = Res.string.auth_error_unexpected
        } catch (e: Throwable) {
            // Not only exceptions: the web's engine reports a failed request as an Error.
            failure = Res.string.auth_error_network
        }
    }

    // Error at the top of the content, then the filters (UXD-002 §5).
    failure?.let { ErrorCard(it) }
    MuscleGroupFilters(group) { group = it }
    val loaded = records
    if (loaded == null) {
        // Loading: grey shapes where the cards will be, no text (UXD-002 §5).
        if (failure == null) repeat(LOADING_CARDS) { SkeletonBlock(height = 96.dp) }
        return
    }
    prsToShow(loaded, group).forEach { record ->
        Card {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MuscleGroupDot(record.mainMuscleGroup)
                Line(record.exerciseName)
            }
            // The group's name as well as its dot, so that the group is not marked by colour alone (UXD-002 §3 PRs).
            BasicText(ScreenLabels.muscleGroup(record.mainMuscleGroup), style = AppTheme.small.toTextStyle(AppTheme.textMuted))
            // "<reps> × <weight>" (DES-001 §3.2) in the display face; the score and the date are SA-1 words.
            // A record without added weight shows its reps and date only (CP-005/US-4.AC-10, ARCH-005 D-4, §3.2).
            if (record.weightKg == 0.0) {
                BasicText(setText(record.reps, record.weightKg), style = AppTheme.title.toTextStyle())
            } else {
                BasicText("${record.reps} × ${plainNumber(record.weightKg)} kg", style = AppTheme.title.toTextStyle())
                Line("Score: ${plainNumber(record.setScore)}")
            }
            val date = record.performedAt.localDate
            Line("${date.day} ${MONTH_NAMES[date.month.ordinal]} ${date.year}")
        }
    }
}

private const val LOADING_CARDS = 3
