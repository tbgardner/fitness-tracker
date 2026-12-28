@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.calendar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import io.github.tbgardner.fitness.app.LocalClock
import io.github.tbgardner.fitness.app.LocalTimeZone
import io.github.tbgardner.fitness.app.auth.rememberNoticeReport
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.ui.ErrorCard
import io.github.tbgardner.fitness.app.ui.Line
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.SkeletonBlock
import io.github.tbgardner.fitness.app.ui.StartButton
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
import io.github.tbgardner.fitness.app.workouts.UnsavedState
import io.github.tbgardner.fitness.app.workouts.UnsavedWorkout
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
 * [onDay] is told the selected day while its month is shown, else null: the day a new workout is logged on (CP-002/US-3.AC-2).
 */
@Composable
internal fun CalendarScreen(
    apiClient: FitnessApiClient,
    onOpenWorkout: (String) -> Unit,
    onLogWorkout: () -> Unit,
    onDay: (LocalDate?) -> Unit,
    wide: Boolean = false,
    cache: DayWorkoutCache = remember { DayWorkoutCache() },
    startText: String = ScreenLabels.LOG_WORKOUT,
    startEnabled: Boolean = true,
    // The day of a workout that was just saved: the calendar opens on its month with the day selected (CP-005/US-3.AC-9).
    initialDay: LocalDate? = null,
    // The day of a workout found saved when the app started: selected when it is in the current month.
    recoveredDay: LocalDate? = null,
    saves: SaveView? = null,
) {
    val today = LocalClock.current.now().toLocalDateTime(LocalTimeZone.current).date
    var month by remember { mutableStateOf((initialDay ?: today).let { LocalDate(it.year, it.month, 1) }) }
    // The wide layout selects today when the screen opens (SPEC-002/US-6.AC-4); the phone layout selects nothing until a tap.
    // A workout that is being saved or not saved on a day of the current month has its day selected when the calendar is opened, so
    // that its card is in sight (CP-005/US-3.AC-6).
    // Changes that only wait for a save don't select a day: the user chooses it (CP-005/US-1.AC-5).
    val editDay = saves?.edit?.takeIf { it.state != UnsavedState.Changes }?.date
    val unsavedDay = (saves?.unsaved?.date ?: editDay ?: recoveredDay)?.takeIf { it.year == today.year && it.month == today.month }
    var selected by remember { mutableStateOf<LocalDate?>(initialDay ?: unsavedDay ?: if (wide) today else null) }
    var loaded by remember { mutableStateOf<Loaded>(Loaded.Loading) }
    // The month `loaded` belongs to: a save that is confirmed loads it again behind what is shown, without grey shapes.
    var loadedMonth by remember { mutableStateOf<LocalDate?>(null) }
    // A workout found saved when the app started, which the check settles after the calendar is shown (CP-005/US-3.AC-6).
    LaunchedEffect(recoveredDay) {
        if (recoveredDay != null && selected == null && recoveredDay.year == today.year && recoveredDay.month == today.month) {
            selected = recoveredDay
        }
    }
    LaunchedEffect(wide) { if (wide && selected == null) selected = today }
    // A day selected in a month that is no longer shown is out of sight, so it doesn't date a new workout.
    val visibleDay = selected?.takeIf { it.year == month.year && it.month == month.month }
    SideEffect { onDay(visibleDay) }

    val noticeRequired = rememberNoticeReport()
    LaunchedEffect(month, saves?.saved) {
        val again = loadedMonth == month && loaded is Loaded.Workouts
        if (!again) loaded = Loaded.Loading
        val last = month.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
        try {
            loaded = Loaded.Workouts(apiClient.listWorkouts(month, last))
            loadedMonth = month
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            noticeRequired(e)
            // Any failure, ApiException or not (the web's engine reports a failed request as an Error): the catch-all message.
            if (!again) loaded = Loaded.Failed
        }
    }
    // The answer of a confirmed save is shown on its day at once, without another request (ARCH-005 D-6).
    val answer = saves?.answer
    remember(answer) { answer?.let { cache[it.id] = it } }
    val unsaved = saves?.unsaved
    val listed = (loaded as? Loaded.Workouts)?.summaries.orEmpty()
    val summaries = buildList {
        // A workout the keeper is saving, or could not save, is shown once, by the id they share (ARCH-005 D-6).
        // The answer of a confirmed save replaces the workout of the list, which may be older (a saved workout that was changed).
        addAll(listed.filter { it.id != unsaved?.id && it.id != answer?.id })
        if (loaded is Loaded.Workouts && answer != null && answer.localDate.let { it.year == month.year && it.month == month.month }) {
            add(answer.toSummary())
        }
    }
    val unsavedInMonth = saves?.marked.orEmpty().filter { it.date.year == month.year && it.date.month == month.month }
    val month0 = month
    val monthSection: @Composable () -> Unit = {
        MonthSection(month0, { month = it }, loaded, summaries, selected, today, unsavedInMonth) { selected = it }
    }

    if (wide) {
        WideCalendar(
            apiClient,
            cache,
            loaded,
            summaries,
            selected,
            onOpenWorkout,
            onLogWorkout,
            monthSection,
            startText,
            startEnabled,
            saves,
        )
        return
    }
    monthSection()
    selected?.let { day ->
        // Each workout of the day shows its sets as tiles, loaded once per session (ARCH-005 D-7).
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DayItems(apiClient, cache, summaries, day, saves, onOpenWorkout, card = true)
        }
    }
    // Room under the content for the floating "Log workout" button, so that it never hides the last row.
    Spacer(Modifier.height(72.dp))
}

/** The month's header, grid and legend, with the failure message and the empty month's card where they apply. */
@Composable
private fun MonthSection(
    month: LocalDate,
    onMonth: (LocalDate) -> Unit,
    loaded: Loaded,
    summaries: List<WorkoutSummaryDto>,
    selected: LocalDate?,
    today: LocalDate,
    unsaved: List<UnsavedWorkout>,
    onSelect: (LocalDate) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // The month between two arrow buttons whose words are only their accessibility labels (CP-005/US-8.AC-1, ARCH-005 §3.2).
        ArrowButton(ScreenLabels.PREVIOUS_MONTH, forward = false) { onMonth(month.minus(1, DateTimeUnit.MONTH)) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Line("${MONTH_NAMES[month.month.ordinal]} ${month.year}") }
        ArrowButton(ScreenLabels.NEXT_MONTH, forward = true) { onMonth(month.plus(1, DateTimeUnit.MONTH)) }
    }
    if (loaded == Loaded.Failed) ErrorCard(Res.string.auth_error_unexpected)
    MonthGrid(month, summaries, selected, today, ready = loaded != Loaded.Loading, unsaved = unsaved, onSelect = onSelect)
    Legend()
    if (loaded is Loaded.Workouts && summaries.isEmpty() && unsaved.isEmpty()) EmptyMonth()
}

/** A 48 dp arrow button with no drawn words; [label] names it for screen readers. */
@Composable
private fun ArrowButton(label: String, forward: Boolean, onClick: () -> Unit) {
    val colour = AppTheme.accent
    Box(
        modifier = Modifier
            .size(48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(24.dp)) {
            val w = size.width
            val h = size.height
            val x0 = if (forward) w * 0.35f else w * 0.65f
            val x1 = if (forward) w * 0.65f else w * 0.35f
            val path = Path().apply {
                moveTo(x0, h * 0.2f)
                lineTo(x1, h * 0.5f)
                lineTo(x0, h * 0.8f)
            }
            drawPath(path, colour, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private val WideMonthMax = 560.dp
private val WideContentMax = 1200.dp

/**
 * The wide layout (DES-002 D-4, UXD-002 §3): the month (at most 560 dp wide, 60 % of the width at the narrowest) and next to it the
 * day panel, which scrolls on its own so that the month stays in view. The calendar's "Log workout" button stays at the top; a day
 * with no workout also has the panel's own (DES-002 §13: two buttons, told apart by the group "Day panel").
 */
@Composable
private fun WideCalendar(
    apiClient: FitnessApiClient,
    cache: DayWorkoutCache,
    loaded: Loaded,
    summaries: List<WorkoutSummaryDto>,
    selected: LocalDate?,
    onOpenWorkout: (String) -> Unit,
    onLogWorkout: () -> Unit,
    monthSection: @Composable () -> Unit,
    startText: String,
    startEnabled: Boolean,
    saves: SaveView?,
) {
    val dayWorkouts = summaries.filter { it.localDate == selected }
    // At most 1200 dp wide, at the left of the window (ARCH-005 D-9).
    Column(
        Modifier.widthIn(max = WideContentMax).fillMaxSize().padding(horizontal = 24.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val monthWidth = min(WideMonthMax, maxWidth * 0.6f)
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(
                    Modifier.width(monthWidth).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) { monthSection() }
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    DayPanel(apiClient, cache, loaded, dayWorkouts, selected, saves, onOpenWorkout)
                    // The one "Log workout" button, at the bottom right of the panel, outside its scrolling content (CP-005/US-8.AC-5).
                    Box(Modifier.fillMaxSize()) {
                        StartButton(
                            startText,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                            enabled = startEnabled,
                            onClick = onLogWorkout,
                        )
                    }
                }
            }
        }
    }
}

/**
 * The group "Day panel" (DES-002 §3.2): per workout of the selected day its time, its exercises and their sets, one getWorkout per
 * workout (AP-1); for a day with no workout only the button "Log workout". It scrolls when its content is taller than the window.
 */
@Composable
private fun DayPanel(
    apiClient: FitnessApiClient,
    cache: DayWorkoutCache,
    loaded: Loaded,
    dayWorkouts: List<WorkoutSummaryDto>,
    day: LocalDate?,
    saves: SaveView?,
    onOpenWorkout: (String) -> Unit,
) {
    val daySelected = day != null
    val unsavedOfDay = saves?.unsaved?.takeIf { it.date == day }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .background(AppTheme.surface, RoundedCornerShape(AppTheme.cornerLarge))
            .semantics { contentDescription = ScreenLabels.DAY_PANEL }
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // The button floats over the panel's bottom right: the content scrolls clear of it.
        val clearOfButton = Modifier.height(72.dp)
        when {
            // The workout that is being saved or not saved is shown whatever the month's list did (CP-005/US-3.AC-3).
            unsavedOfDay != null && loaded !is Loaded.Workouts -> DayItems(
                apiClient,
                cache,
                emptyList(),
                day!!,
                saves,
                onOpenWorkout,
                card = false,
            )
            loaded == Loaded.Loading && daySelected -> SkeletonBlock()
            loaded !is Loaded.Workouts || !daySelected -> Unit
            dayWorkouts.isEmpty() && unsavedOfDay == null -> Line(ScreenLabels.NO_WORKOUTS_ON_THIS_DAY)
            else -> DayItems(apiClient, cache, dayWorkouts, day!!, saves, onOpenWorkout, card = false)
        }
        Spacer(clearOfButton)
    }
}

/**
 * The selected [day]'s workouts in the order of their times: the saved ones, and the one that is being saved or "Not saved"
 * (CP-005/US-3, UXD-005 §3).
 */
@Composable
private fun DayItems(
    apiClient: FitnessApiClient,
    cache: DayWorkoutCache,
    summaries: List<WorkoutSummaryDto>,
    day: LocalDate,
    saves: SaveView?,
    onOpenWorkout: (String) -> Unit,
    card: Boolean,
) {
    fun WorkoutSummaryDto.timeText() = performedAt.dateTime.time.let {
        "${it.hour.toString().padStart(2, '0')}:${it.minute.toString().padStart(2, '0')}"
    }
    val unsaved = saves?.unsaved?.takeIf { it.date == day }
    val items = summaries.filter { it.localDate == day }
    val before = if (unsaved == null) items else items.filter { it.timeText() <= unsaved.time }
    val after = items - before.toSet()
    val edit = saves?.edit
    before.forEach { SavedDayWorkout(apiClient, cache, it, onOpenWorkout, card, saves, edit?.takeIf { e -> e.id == it.id }) }
    if (unsaved != null && saves != null) UnsavedWorkoutCard(unsaved, saves.onTryAgain, saves.onOpen, card)
    after.forEach { SavedDayWorkout(apiClient, cache, it, onOpenWorkout, card, saves, edit?.takeIf { e -> e.id == it.id }) }
}

/**
 * A saved workout of the day with what the keeper knows of it: with unsaved changes it says so above its saved sets, and while their
 * save runs or after it failed, its card follows it (CP-005/US-1.AC-5, US-3.AC-8).
 */
@Composable
private fun SavedDayWorkout(
    apiClient: FitnessApiClient,
    cache: DayWorkoutCache,
    summary: WorkoutSummaryDto,
    onOpenWorkout: (String) -> Unit,
    card: Boolean,
    saves: SaveView?,
    mine: UnsavedWorkout?,
) {
    DayWorkout(
        apiClient,
        cache,
        summary,
        onOpenWorkout,
        card = card,
        note = if (mine?.state == UnsavedState.Changes) ScreenLabels.UNSAVED_CHANGES else null,
        fresh = saves?.answer?.takeIf { it.id == summary.id },
    )
    if (mine != null && mine.state != UnsavedState.Changes && saves != null) {
        UnsavedWorkoutCard(mine, saves.onTryAgainEdit, { saves.onOpenEdit(mine.id) }, card)
    }
}

/** The empty month's card (UXD-002 §3): a dashed outline, the message and a "Log workout" button next to it. */
@Composable
private fun EmptyMonth() {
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
    }
}

@Composable
private fun MonthGrid(
    month: LocalDate,
    summaries: List<WorkoutSummaryDto>,
    selected: LocalDate?,
    today: LocalDate,
    ready: Boolean,
    unsaved: List<UnsavedWorkout>,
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
                            DayCell(
                                date,
                                groups,
                                date == selected,
                                date == today,
                                unsaved.filter { it.date == date }.map { it.state },
                            ) { onSelect(date) }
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
internal fun DayCell(
    date: LocalDate,
    groups: Set<MuscleGroup>,
    selected: Boolean,
    isToday: Boolean,
    states: List<UnsavedState> = emptyList(),
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(AppTheme.cornerSmall)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = ScreenLabels.calendarDay(date.toString())
                this.selected = selected
            },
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
        Column(Modifier.fillMaxWidth().align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText("${date.day}", style = AppTheme.body.toTextStyle(if (selected) AppTheme.onAccent else AppTheme.text))
            // The row keeps the dots' height without dots, so the numbers of a week are at one height.
            Row(Modifier.heightIn(min = AppTheme.dot), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                MuscleGroup.entries.filter { it in groups }.forEach { group ->
                    Box(
                        Modifier
                            .size(AppTheme.dot)
                            .background(AppTheme.muscleGroups[group.ordinal], CircleShape)
                            .semantics { contentDescription = ScreenLabels.dot(group) },
                    )
                }
                // A workout being saved or not saved: a mark and its words after the dots, so not by colour alone (CP-005/US-3.AC-1).
                states.distinct().forEach { state ->
                    Box(
                        Modifier.semantics {
                            contentDescription = when (state) {
                                UnsavedState.Saving -> ScreenLabels.CELL_SAVING
                                UnsavedState.NotSaved -> ScreenLabels.NOT_SAVED
                                UnsavedState.Changes -> ScreenLabels.UNSAVED_CHANGES
                            }
                        },
                    ) {
                        SaveMark(
                            state,
                            if (selected) {
                                AppTheme.onAccent
                            } else if (state == UnsavedState.NotSaved) {
                                AppTheme.error
                            } else {
                                AppTheme.text
                            },
                        )
                    }
                }
            }
        }
        // The ring is drawn without a label: Android leaves out of the accessibility tree what a labelled node covers, so a labelled
        // ring hid today's number and dots from screen readers (CP-001/NFR-7, FLC-086). "Today" is on a small box below the dots
        // instead, the last part of the cell, so that it ends the cell's merged label (DES-002 §3.2).
        if (isToday) {
            Box(Modifier.matchParentSize().border(AppTheme.todayRing, AppTheme.focus, shape))
            Box(Modifier.align(Alignment.BottomCenter).size(1.dp).semantics { contentDescription = ScreenLabels.TODAY })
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
