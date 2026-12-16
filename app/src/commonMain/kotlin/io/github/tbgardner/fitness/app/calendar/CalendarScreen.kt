@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.LocalClock
import io.github.tbgardner.fitness.app.LocalTimeZone
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.ui.ErrorCard
import io.github.tbgardner.fitness.app.ui.Line
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.SkeletonBlock
import io.github.tbgardner.fitness.app.ui.StartButton
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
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
 * (US-8.AC-5). Today's cell has a ring and ", Today" in its label (SPEC-002/US-5.AC-1, D-6); a loaded month without a workout shows the
 * group "Empty month" with its own "Log workout" button (US-5.AC-3, AP-1), and still shows the days, the headers and the legend.
 */
@Composable
internal fun CalendarScreen(apiClient: FitnessApiClient, onOpenWorkout: (String) -> Unit, onLogWorkout: () -> Unit) {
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
    MonthGrid(month, summaries, selected, today, ready = loaded != Loaded.Loading) { selected = it }
    Legend()
    if (loaded is Loaded.Workouts && summaries.isEmpty()) EmptyMonth(onLogWorkout)
    selected?.let { day ->
        summaries.filter { it.localDate == day }.forEach { WorkoutRow(it, onOpenWorkout) }
    }
    // Room under the content for the floating "Log workout" button, so that it never hides the last row.
    Spacer(Modifier.height(72.dp))
}

/** The empty month's card (UXD-002 §3): a dashed outline, the message and a "Log workout" button next to it. */
@Composable
private fun EmptyMonth(onLogWorkout: () -> Unit) {
    val outline = AppTheme.border
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                drawRoundRect(
                    color = outline,
                    cornerRadius = CornerRadius(20.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
                )
            }
            .padding(16.dp)
            .semantics { contentDescription = ScreenLabels.EMPTY_MONTH },
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Line(ScreenLabels.NO_WORKOUTS_THIS_MONTH)
        StartButton(ScreenLabels.LOG_WORKOUT, onClick = onLogWorkout)
    }
}

@Composable
private fun MonthGrid(
    month: LocalDate,
    summaries: List<WorkoutSummaryDto>,
    selected: LocalDate?,
    today: LocalDate,
    ready: Boolean,
    onSelect: (LocalDate) -> Unit,
) {
    // The month sits on `surface`, where the contrast of every dot colour is computed (D-7).
    Column(Modifier.fillMaxWidth().background(AppTheme.surface, RoundedCornerShape(AppTheme.cornerLarge)).padding(vertical = 8.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            WEEKDAYS.forEach {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    BasicText(it, style = AppTheme.small.toTextStyle(AppTheme.textMuted))
                }
            }
        }
        val leading = month.dayOfWeek.ordinal // Monday is 0
        val days = month.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY).day
        val cells = leading + days
        repeat((cells + 6) / 7) { week ->
            Row(modifier = Modifier.fillMaxWidth()) {
                repeat(7) { column ->
                    val day = week * 7 + column - leading + 1
                    Box(Modifier.weight(1f)) {
                        // The days can be pressed once the month's workouts are loaded, so that what a press lists is complete.
                        if (!ready && day in 1..days) {
                            // Loading: a grey shape in place of the day (UXD-002 §5), no text.
                            SkeletonBlock(Modifier.padding(2.dp))
                        } else if (day in 1..days) {
                            val date = LocalDate(month.year, month.month, day)
                            val groups = summaries.filter { it.localDate == date }.flatMap { it.mainMuscleGroups }.toSet()
                            DayCell(date, groups, date == selected, date == today) { onSelect(date) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * A day: its number and one dot per muscle group in [groups], in the order of BR-5, on the theme's `surface`. Today's cell has a
 * 2 dp ring in `focus` and ", Today" last in its label, so the mark is not colour alone (D-6); a selected cell is filled with the accent.
 */
@Composable
private fun DayCell(date: LocalDate, groups: Set<MuscleGroup>, selected: Boolean, isToday: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(AppTheme.cornerSmall)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = ScreenLabels.calendarDay(date.toString()) },
    ) {
        // The selected fill. On today it is inset by the ring's width and a gap, so that a selected today shows both (D-6).
        if (selected) {
            Box(
                Modifier
                    .matchParentSize()
                    .padding(if (isToday) AppTheme.todayRing + 2.dp else 0.dp)
                    .background(AppTheme.accent, shape),
            )
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText("${date.day}", style = AppTheme.body.toTextStyle(if (selected) AppTheme.onAccent else AppTheme.text))
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                MuscleGroup.entries.filter { it in groups }.forEach { group ->
                    Box(
                        Modifier
                            .size(AppTheme.dot)
                            .background(AppTheme.muscleGroups[group.ordinal], CircleShape)
                            .semantics { contentDescription = ScreenLabels.dot(group) },
                    )
                }
            }
        }
        // The ring is the last part of the cell, so its label ends the cell's merged label (DES-002 §3.2).
        if (isToday) {
            Box(
                Modifier
                    .matchParentSize()
                    .border(AppTheme.todayRing, AppTheme.focus, shape)
                    .semantics { contentDescription = ScreenLabels.TODAY },
            )
        }
    }
}

/** One entry per muscle group: its colour and its name. */
@Composable
private fun Legend() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppTheme.surface, RoundedCornerShape(AppTheme.cornerLarge))
            .padding(12.dp)
            .semantics { contentDescription = ScreenLabels.LEGEND },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Line(ScreenLabels.LEGEND)
        }
        MuscleGroup.entries.chunked(3).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { group ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(Modifier.size(8.dp).background(AppTheme.muscleGroups[group.ordinal], CircleShape))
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
