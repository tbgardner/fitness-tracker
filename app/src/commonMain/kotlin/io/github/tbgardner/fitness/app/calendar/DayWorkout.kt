@file:OptIn(ExperimentalTime::class, ExperimentalLayoutApi::class)

package io.github.tbgardner.fitness.app.calendar

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.auth.rememberNoticeReport
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.ui.Line
import io.github.tbgardner.fitness.app.ui.Message
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.SkeletonBlock
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutSummaryDto
import io.github.tbgardner.fitness.shared.calculation.setText
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.ExperimentalTime

/**
 * The workouts the calendar has loaded with getWorkout, kept for the session (ARCH-005 D-7): selecting a day again sends no second
 * request. A save or a deletion of a workout changes it, so the screens that save or delete call [clear].
 */
internal class DayWorkoutCache {
    private val workouts = mutableMapOf<String, WorkoutDto>()

    operator fun get(id: String): WorkoutDto? = workouts[id]

    operator fun set(id: String, workout: WorkoutDto) {
        workouts[id] = workout
    }

    private val summaries = mutableMapOf<String, WorkoutSummaryDto>()

    /** The listed workout [id], kept so that it can still be opened (names and time only) when its sets can't be loaded. */
    fun summary(id: String): WorkoutSummaryDto? = summaries[id]

    fun remember(summary: WorkoutSummaryDto) {
        summaries[summary.id] = summary
    }

    fun clear() = workouts.clear()
}

/**
 * A workout of the selected day, on every layout (CP-005/US-7, ARCH-005 D-7, §3.2): the group "Workout <HH:mm>" that opens the
 * workout and holds the time, each exercise's name and its sets as tiles. The sets come from getWorkout, or from [cache] when they
 * were loaded before. When they can't be loaded the exercise names of [summary] stay, the load error message is shown, and the
 * workout still opens. [card] puts the workout on its own card (phones); the wide day panel is a card already.
 */
@Composable
internal fun DayWorkout(
    apiClient: FitnessApiClient,
    cache: DayWorkoutCache,
    summary: WorkoutSummaryDto,
    onOpen: (String) -> Unit,
    card: Boolean,
    // A line above the sets, "Unsaved changes" for a workout whose changes are kept (CP-005/US-1.AC-5).
    note: String? = null,
    // The answer of a save that was just confirmed: the sets it holds replace what was shown (ARCH-005 D-6).
    fresh: WorkoutDto? = null,
) {
    cache.remember(summary)
    var workout by remember(summary.id, fresh) { mutableStateOf(fresh ?: cache[summary.id]) }
    var failed by remember(summary.id) { mutableStateOf(false) }
    val noticeRequired = rememberNoticeReport()
    LaunchedEffect(summary.id) {
        if (cache[summary.id] != null) return@LaunchedEffect
        try {
            val loaded = apiClient.getWorkout(summary.id)
            cache[summary.id] = loaded
            workout = loaded
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            noticeRequired(e)
            failed = true // the existing load error message (ARCH-005 §3.2)
        }
    }
    val time = summary.performedAt.dateTime.time
    fun Int.pad() = toString().padStart(2, '0')
    val timeText = "${time.hour.pad()}:${time.minute.pad()}"
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(AppTheme.cornerLarge)
    Column(
        // Pressed like a button, but its texts stay separate nodes (a clickable would merge them into one label).
        modifier = Modifier
            .fillMaxWidth()
            .then(if (card) Modifier.background(AppTheme.surface, shape).padding(16.dp) else Modifier)
            .heightIn(min = 48.dp)
            .pointerInput(summary.id) { detectTapGestures { onOpen(summary.id) } }
            // Keyboard: the group takes focus (shown by the theme's focus ring) and Enter or Space opens it (WCAG 2.1.1).
            .onKeyEvent { event ->
                val opens = event.key == Key.Enter || event.key == Key.NumPadEnter || event.key == Key.Spacebar
                if (opens && event.type == KeyEventType.KeyUp) onOpen(summary.id)
                opens
            }
            .then(if (focused) Modifier.border(AppTheme.todayRing, AppTheme.focus, RoundedCornerShape(AppTheme.cornerSmall)) else Modifier)
            .focusable(interactionSource = interaction)
            // The group's own text is its time, so that it is found by it as a button; its children stay separate nodes on every
            // layout, which the browser's accessibility tree needs (TC-6.1.1, TC-7.1.1).
            .semantics {
                text = AnnotatedString(timeText)
                role = Role.Button
                contentDescription = ScreenLabels.workoutGroup(timeText)
                onClick { onOpen(summary.id).let { true } }
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Line(timeText)
        if (note != null) Line(note)
        val exercises = workout?.exercises
        if (exercises == null) {
            summary.exerciseNames.forEach { ExerciseName(it) }
            // Loading: grey shapes in place of the sets (UXD-005 §5); an error shows the message instead.
            if (!failed) SkeletonBlock(height = 36.dp)
        } else {
            exercises.forEach { exercise ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ExerciseName(exercise.exerciseName)
                    SetTiles(exercise.sets)
                }
            }
        }
        if (failed) Message(Res.string.auth_error_unexpected, isError = true)
    }
}

/** An exercise's name, in the `title` style but not drawn upper case: the browser's accessibility tree then holds it as text. */
@Composable
private fun ExerciseName(name: String) {
    BasicText(name, style = AppTheme.title.toTextStyle())
}

/** [sets] as tiles in order; a set and the drops after it are one group "Drop set", each drop joined to the set before by an arrow. */
@Composable
private fun SetTiles(sets: List<SetDto>) {
    val groups = mutableListOf<MutableList<SetDto>>()
    sets.forEachIndexed { index, set ->
        if (set.drop && index > 0) groups.last() += set else groups += mutableListOf(set)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        groups.forEach { group ->
            if (group.size == 1) {
                SetTile(group.single())
            } else {
                Row(
                    modifier = Modifier.semantics { contentDescription = ScreenLabels.DROP_SET },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    group.forEachIndexed { i, set ->
                        if (i > 0) DropArrow()
                        SetTile(set)
                    }
                }
            }
        }
    }
}

/** One set as a small tile with its text (ARCH-005 D-4). */
@Composable
private fun SetTile(set: SetDto) {
    val shape = RoundedCornerShape(AppTheme.cornerSmall)
    Row(
        Modifier.background(
            AppTheme.surfaceRaised,
            shape,
        ).border(1.dp, AppTheme.border, shape).padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        BasicText(setText(set.reps, set.weightKg), style = AppTheme.bodyStrong.toTextStyle())
    }
}

/** The arrow from a set to its drop; decoration, with no label. */
@Composable
private fun DropArrow() {
    val colour = AppTheme.accent
    Canvas(Modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(colour, Offset(w * 0.1f, h * 0.5f), Offset(w * 0.9f, h * 0.5f), stroke.width, StrokeCap.Round)
        val head = Path().apply {
            moveTo(w * 0.55f, h * 0.2f)
            lineTo(w * 0.9f, h * 0.5f)
            lineTo(w * 0.55f, h * 0.8f)
        }
        drawPath(head, colour, style = stroke)
    }
}
