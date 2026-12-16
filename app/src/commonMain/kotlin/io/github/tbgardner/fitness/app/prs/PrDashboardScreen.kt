package io.github.tbgardner.fitness.app.prs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.calendar.MONTH_NAMES
import io.github.tbgardner.fitness.app.exercises.MuscleGroupFilters
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_network
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.ui.Card
import io.github.tbgardner.fitness.app.ui.ErrorCard
import io.github.tbgardner.fitness.app.ui.LoadingShape
import io.github.tbgardner.fitness.app.ui.MuscleGroupDot
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.Title
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.PersonalRecordDto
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
 * (US-9.AC-4). Restyled as UXD-002 §3 and §5 describe: a title, the filter chips, one card per PR; grey shapes while it loads
 * and the error message on a card when it can't be read. The empty list shows nothing (Q-TASK-24-1).
 */
@Composable
internal fun PrDashboardScreen(apiClient: FitnessApiClient) {
    var records by remember { mutableStateOf<List<PersonalRecordDto>>(emptyList()) }
    var failure by remember { mutableStateOf<StringResource?>(null) }
    var group by remember { mutableStateOf<MuscleGroup?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(apiClient) {
        failure = null
        loading = true
        try {
            records = apiClient.listPersonalRecords()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            failure = Res.string.auth_error_unexpected
        } catch (e: Throwable) {
            // Not only exceptions: the web's engine reports a failed request as an Error.
            failure = Res.string.auth_error_network
        }
        loading = false
    }

    Title(ScreenLabels.PRS)
    failure?.let { ErrorCard(it) }
    MuscleGroupFilters(group) { group = it }
    if (loading) {
        // Grey shapes where the cards will be (UXD-002 §5): no text, no spinner.
        repeat(LOADING_CARDS) { LoadingShape(Modifier.fillMaxWidth().height(LOADING_CARD_HEIGHT)) }
        return
    }
    prsToShow(records, group).forEach { PrCard(it) }
}

private const val LOADING_CARDS = 4
private val LOADING_CARD_HEIGHT = 88.dp

/** One PR: its dot, the exercise and its muscle group, the set in the display face, and the score under it (UXD-002 §3). */
@Composable
private fun PrCard(record: PersonalRecordDto) {
    Card {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MuscleGroupDot(record.mainMuscleGroup)
            Column(Modifier.weight(1f)) {
                BasicText(record.exerciseName, style = AppTheme.bodyStrong.toTextStyle())
                BasicText(ScreenLabels.muscleGroup(record.mainMuscleGroup), style = AppTheme.small.toTextStyle(AppTheme.textMuted))
            }
        }
        // "<reps> × <weight>" (DES-001 §3.2) in the display face; not upper case, so "kg" keeps its letters. The score and the
        // date are SA-1 words.
        BasicText(
            "${record.reps} × ${plainNumber(record.weightKg)} kg",
            style = AppTheme.title.toTextStyle(AppTheme.accent),
        )
        BasicText("Score: ${plainNumber(record.setScore)}", style = AppTheme.small.toTextStyle(AppTheme.textSecondary))
        val date = record.performedAt.localDate
        BasicText("${date.day} ${MONTH_NAMES[date.month.ordinal]} ${date.year}", style = AppTheme.caption.toTextStyle(AppTheme.textMuted))
    }
}
