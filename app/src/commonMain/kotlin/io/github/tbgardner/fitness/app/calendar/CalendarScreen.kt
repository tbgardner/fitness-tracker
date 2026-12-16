@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.tbgardner.fitness.app.LocalClock
import io.github.tbgardner.fitness.app.LocalTimeZone
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.ui.ErrorCard
import io.github.tbgardner.fitness.app.ui.Line
import io.github.tbgardner.fitness.app.ui.LoadingShape
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.WorkoutSummaryDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.ExperimentalTime

/**
 * The colours of the dots and the legend (SPEC-001/BR-5): one distinct colour per muscle group, from the Okabe-Ito
 * colour-blind-safe palette that DES-001 §7 names (Q-12). The dot order is the enum's.
 */
internal fun dotColour(group: MuscleGroup): Color = when (group) {
    MuscleGroup.CHEST -> Color(0xFFD55E00)
    MuscleGroup.BACK -> Color(0xFF0072B2)
    MuscleGroup.LEGS -> Color(0xFF009E73)
    MuscleGroup.SHOULDERS -> Color(0xFFCC79A7)
    MuscleGroup.ARMS -> Color(0xFFE69F00)
    MuscleGroup.CORE -> Color(0xFF000000)
}

// A dark outline gives every dot at least 3:1 contrast whatever its fill (WCAG 2.1 SC 1.4.11; Q-TASK-54-3 option b).
private val DotOutline = Color(0xFF1C1B1F)

internal val MONTH_NAMES =
    listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

private val WEEKDAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

private sealed interface Loaded {
    data object Loading : Loaded

    data object Failed : Loaded

    class Workouts(val summaries: List<WorkoutSummaryDto>) : Loaded
}

/**
 * The calendar (SPEC-001/US-8): a month with weeks starting on Monday, a dot per distinct main muscle group trained on each
 * day (listWorkouts, BR-5), "Previous month" and "Next month", a legend, and the workouts of the tapped day, each of which
 * [onOpenWorkout] opens. It opens on the current month in the device's time zone and is loaded afresh each time it is shown
 * (US-8.AC-5).
 */
@Composable
internal fun CalendarScreen(apiClient: FitnessApiClient, onOpenWorkout: (String) -> Unit) {
    val today = LocalClock.current.now().toLocalDateTime(LocalTimeZone.current).date
    var month by remember { mutableStateOf(LocalDate(today.year, today.month, 1)) }
    var selected by remember { mutableStateOf<LocalDate?>(null) }
    var loaded by remember { mutableStateOf<Loaded>(Loaded.Loading) }

    LaunchedEffect(month) {
        loaded = Loaded.Loading
        val last = month.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
        loaded =
            try {
                Loaded.Workouts(apiClient.listWorkouts(month, last))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Any failure, ApiException or not (the web's engine reports a failed request as an Error): the catch-all message.
                Loaded.Failed
            }
    }
    val summaries = (loaded as? Loaded.Workouts)?.summaries.orEmpty()

    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { TextButton(ScreenLabels.PREVIOUS_MONTH, onClick = { month = month.minus(1, DateTimeUnit.MONTH) }) }
        Line("${MONTH_NAMES[month.month.ordinal]} ${month.year}")
        Box(Modifier.weight(1f)) { TextButton(ScreenLabels.NEXT_MONTH, onClick = { month = month.plus(1, DateTimeUnit.MONTH) }) }
    }
    when (loaded) {
        Loaded.Failed -> ErrorCard(Res.string.auth_error_unexpected)
        else -> Unit
    }
    MonthGrid(month, summaries, selected, ready = loaded != Loaded.Loading) { selected = it }
    Legend()
    selected?.let { day ->
        summaries.filter { it.localDate == day }.forEach { WorkoutRow(it, onOpenWorkout) }
    }
}

@Composable
private fun MonthGrid(
    month: LocalDate,
    summaries: List<WorkoutSummaryDto>,
    selected: LocalDate?,
    ready: Boolean,
    onSelect: (LocalDate) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        WEEKDAYS.forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Line(it) } }
    }
    val leading = month.dayOfWeek.ordinal // Monday is 0
    val days = month.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY).day
    val cells = leading + days
    repeat((cells + 6) / 7) { week ->
        Row(modifier = Modifier.fillMaxWidth()) {
            repeat(7) { column ->
                val day = week * 7 + column - leading + 1
                Box(Modifier.weight(1f)) {
                    // The days can be pressed once the month's workouts are loaded, so that what a press lists is complete; until
                    // then grey shapes stand where they will be (UXD-002 §5).
                    if (!ready && day in 1..days) {
                        LoadingShape(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(2.dp))
                    } else if (day in 1..days) {
                        val date = LocalDate(month.year, month.month, day)
                        val groups = summaries.filter { it.localDate == date }.flatMap { it.mainMuscleGroups }.toSet()
                        DayCell(date, groups, date == selected) { onSelect(date) }
                    }
                }
            }
        }
    }
}

/** A day: its number and one dot per muscle group in [groups], in the order of BR-5. */
@Composable
private fun DayCell(date: LocalDate, groups: Set<MuscleGroup>, selected: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .border(if (selected) 2.dp else 0.dp, if (selected) Color(0xFF1B5E9E) else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = ScreenLabels.calendarDay(date.toString()) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText("${date.day}", style = TextStyle(color = Color(0xFF1C1B1F), fontSize = 16.sp))
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            MuscleGroup.entries.filter { it in groups }.forEach { group ->
                Box(
                    Modifier
                        .size(8.dp)
                        .background(dotColour(group), CircleShape)
                        .border(1.dp, DotOutline, CircleShape)
                        .semantics { contentDescription = ScreenLabels.dot(group) },
                )
            }
        }
    }
}

/** One entry per muscle group: its colour and its name. */
@Composable
private fun Legend() {
    Column(modifier = Modifier.semantics { contentDescription = ScreenLabels.LEGEND }) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Line(ScreenLabels.LEGEND)
        }
        MuscleGroup.entries.chunked(3).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { group ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(8.dp).background(dotColour(group), CircleShape).border(1.dp, DotOutline, CircleShape))
                        Line(ScreenLabels.muscleGroup(group))
                    }
                }
            }
        }
    }
}

/** A workout of the tapped day: its time and exercise names; pressing it opens the workout. */
@Composable
private fun WorkoutRow(summary: WorkoutSummaryDto, onOpen: (String) -> Unit) {
    val time = summary.performedAt.dateTime.time
    fun Int.pad() = toString().padStart(2, '0')
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { onOpen(summary.id) },
        verticalArrangement = Arrangement.Center,
    ) {
        Line("${time.hour.pad()}:${time.minute.pad()}")
        summary.exerciseNames.forEach { Line(it) }
    }
}
