@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.workouts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.LocalClock
import io.github.tbgardner.fitness.app.LocalTimeZone
import io.github.tbgardner.fitness.app.auth.rememberNoticeReport
import io.github.tbgardner.fitness.app.exercises.ExercisePicker
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.alert_ok
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.resources.workout_error_future_date
import io.github.tbgardner.fitness.app.resources.workout_error_no_exercises
import io.github.tbgardner.fitness.app.resources.workout_error_no_sets
import io.github.tbgardner.fitness.app.resources.workout_error_not_saved
import io.github.tbgardner.fitness.app.resources.workout_error_reps
import io.github.tbgardner.fitness.app.resources.workout_error_too_many_exercises
import io.github.tbgardner.fitness.app.resources.workout_error_too_many_sets
import io.github.tbgardner.fitness.app.resources.workout_error_weight
import io.github.tbgardner.fitness.app.resources.workout_first_time
import io.github.tbgardner.fitness.app.rest.LocalRestKeeper
import io.github.tbgardner.fitness.app.rest.NotificationsExplanation
import io.github.tbgardner.fitness.app.rest.RestBar
import io.github.tbgardner.fitness.app.rest.RestOverBar
import io.github.tbgardner.fitness.app.rest.RestRowSlot
import io.github.tbgardner.fitness.app.rest.RestSight
import io.github.tbgardner.fitness.app.rest.RestTimeChangeRow
import io.github.tbgardner.fitness.app.rest.RestTimeChip
import io.github.tbgardner.fitness.app.rest.RestTimerCard
import io.github.tbgardner.fitness.app.ui.AlertExtra
import io.github.tbgardner.fitness.app.ui.AlertSpec
import io.github.tbgardner.fitness.app.ui.AppAlert
import io.github.tbgardner.fitness.app.ui.AppIcon
import io.github.tbgardner.fitness.app.ui.BackLevel
import io.github.tbgardner.fitness.app.ui.BottomBar
import io.github.tbgardner.fitness.app.ui.BottomStrip
import io.github.tbgardner.fitness.app.ui.Card
import io.github.tbgardner.fitness.app.ui.CardTitle
import io.github.tbgardner.fitness.app.ui.ClosesOnBack
import io.github.tbgardner.fitness.app.ui.ColumnHeading
import io.github.tbgardner.fitness.app.ui.LabelledField
import io.github.tbgardner.fitness.app.ui.LocalBackOrder
import io.github.tbgardner.fitness.app.ui.LocalTopBarControls
import io.github.tbgardner.fitness.app.ui.LocalViewportHeight
import io.github.tbgardner.fitness.app.ui.Message
import io.github.tbgardner.fitness.app.ui.PlusButton
import io.github.tbgardner.fitness.app.ui.PrimaryButton
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.TopBarAction
import io.github.tbgardner.fitness.app.ui.TopBarMenuEntry
import io.github.tbgardner.fitness.app.ui.switchLabel
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.ErrorCode
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.PreviousPerformanceDto
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.calculation.setText
import io.github.tbgardner.fitness.shared.rest.isCurrent
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.ExperimentalTime

/**
 * The log-workout screen (SPEC-001/US-4): date and time, the exercises with their numbered sets, and "Save workout"
 * (createWorkout). A new workout is dated now, or on [day] when that is a past day (CP-002/US-3.AC-2). [onSaved] is called once
 * the API has stored the workout. With an [existing] workout, opened from the
 * calendar (SPEC-001/US-8.AC-4), it shows that workout and saves it with updateWorkout (US-10), lets exercises be removed,
 * and offers "Delete workout" (US-11), whose confirmation shows the date; [onDeleted] is called once deleteWorkout is done.
 * [onCoversNavigation] is told whether an exercise screen is shown over the workout, which hides the phone's navigation bar
 * (SPEC-002/US-2.AC-8).
 * Saving is blocked when the last exercise is removed, and "Delete workout instead" is offered (US-10.AC-3). A save that
 * fails leaves everything entered on screen (US-4.AC-7).
 */
@Composable
internal fun LogWorkoutScreen(
    apiClient: FitnessApiClient,
    onSaved: () -> Unit,
    day: LocalDate? = null,
    existing: WorkoutDto? = null,
    onDeleted: () -> Unit = onSaved,
    onCoversNavigation: (Boolean) -> Unit = {},
    keeper: WorkoutKeeper? = null,
    onDiscarded: () -> Unit = {},
    // A new workout's save was handed to the keeper (ARCH-005 D-6); told the workout's day, so that the calendar shows it.
    onSaving: (LocalDate) -> Unit = { onSaved() },
    // The wide layout of the web (ARCH-005 D-9): two columns of cards and the exercise list always open at the right.
    wide: Boolean = false,
) {
    val excludeWorkoutId = existing?.id
    val backOrder = LocalBackOrder.current
    val clock = LocalClock.current
    val timeZone = LocalTimeZone.current
    // What the saved workout holds as saved: the changes to it are measured against this (CP-005/US-1.AC-5).
    val original = remember { existing?.let { savedWorkoutDraft(it, clock.now(), timeZone).content() } }
    val draft = remember {
        // A saved workout opens with its unsaved changes when it has some (CP-005/US-1.AC-5).
        existing?.let { keeper?.openEdit(it, clock.now(), timeZone) ?: savedWorkoutDraft(it, clock.now(), timeZone) }
            // The unfinished workout of the keeper opens with its own date and time, whichever day is selected (CP-005/US-1.AC-2).
            ?: keeper?.open({ newWorkoutMoment(day, clock.now(), timeZone) }, timeZone)
            ?: WorkoutDraft(newWorkoutMoment(day, clock.now(), timeZone), timeZone)
    }
    // A new workout is kept on the device from the first entry (CP-005/US-1.AC-1, ARCH-005 D-5).
    val kept = if (existing == null) keeper else null
    // The rest timer exists only in a current new workout (CP-006/BR-1): new, and dated at most 12 hours in the past.
    val restKeeper = if (existing == null) LocalRestKeeper.current else null
    // The settings are read when a new workout is opened (ARCH-006 D-5).
    if (restKeeper != null) LaunchedEffect(restKeeper) { restKeeper.opened() }
    // While the date is not a date and time, as when it is being typed, the card stays as it was.
    var restOffered by remember { mutableStateOf(true) }
    draft.performedAt()?.let { restOffered = isCurrent(it.instant, clock.now()) }
    // The workout is no longer current: the rest ends without a flash, its alert with it (ARCH-006 D-1, CP-006/US-1.AC-6).
    if (restKeeper != null) LaunchedEffect(restKeeper, restOffered) { if (!restOffered) restKeeper.dateMovedOut() }
    // A saved workout opened while its own changes are being saved can be read, not changed (ARCH-005 Q-1): it keeps nothing.
    val viewOnly = remember {
        existing != null &&
            keeper?.unsavedEdit?.let { it.id == existing.id && it.state == UnsavedState.Saving } == true
    }
    val gone = remember { Gone().also { it.value = viewOnly } }

    // A set of a new workout is finished once (ARCH-006 D-2); with the timer on, that starts the rest (CP-006/US-2). A saved workout
    // has no rest timer (CP-006/BR-1). [set] is the set of [entry] whose field was left.
    fun finishSetAndStartRest(entry: ExerciseDraft, set: SetDraft) {
        if (existing != null) return
        val now = clock.now()
        val timerOn = restKeeper?.timerOn == true
        if (draft.finishSet(set, now, timerOn) && timerOn && restKeeper != null) {
            restKeeper.start(draft.id, entry.exercise.id, entry.exercise.name, entry.sets.indexOf(set) + 1, now)
        }
    }

    // The screen is left or the app goes to the background: the field that still has the cursor is left too (ARCH-006 D-2).
    fun finishAllSets() {
        draft.exercises.forEach { entry -> entry.sets.toList().forEach { finishSetAndStartRest(entry, it) } }
    }
    if (kept != null) {
        LaunchedEffect(draft) { snapshotFlow { draft.toStored() }.collect { kept.track(draft) } }
        // The screen is left: what was entered is written at once, unless the workout was saved or discarded.
        DisposableEffect(draft) {
            onDispose {
                if (!gone.value) {
                    finishAllSets()
                    kept.track(draft)
                    kept.flush()
                }
            }
        }
        OnAppBackground {
            if (!gone.value) {
                finishAllSets()
                kept.track(draft)
                kept.flush()
            }
        }
    }
    // The changes to a saved workout are kept on the device too, next to the unfinished new workout (CP-005/BR-1).
    val edit = if (existing != null && original != null) keeper else null
    // The first change in this workout while the changes to another one are kept is held back, and the question is asked.
    var held by remember { mutableStateOf(false) }
    var otherFailed by remember { mutableStateOf(false) }
    if (edit != null && existing != null && original != null) {
        LaunchedEffect(draft) {
            snapshotFlow { draft.content() }.collect {
                if (!edit.trackEdit(existing.id, original, draft)) held = true
            }
        }
        DisposableEffect(draft) {
            onDispose {
                if (!gone.value) {
                    edit.trackEdit(existing.id, original, draft)
                    edit.flush()
                }
            }
        }
        OnAppBackground {
            if (!gone.value) {
                edit.trackEdit(existing.id, original, draft)
                edit.flush()
            }
        }
    }
    var confirmingDiscard by remember { mutableStateOf(false) }
    var confirmingDiscardChanges by remember { mutableStateOf(false) }
    // While a save runs an opened saved workout can be read, not changed (ARCH-005 Q-1).
    val locked = viewOnly || (existing != null && keeper?.saving == true)
    val ownChanges = existing != null && edit?.unsavedEdit?.id == existing.id
    var picking by remember { mutableStateOf(false) }
    // The exercise screens cover the phone's navigation bar (SPEC-002/US-2.AC-8); the bar returns when the screen is left.
    DisposableEffect(picking) {
        onCoversNavigation(picking)
        onDispose { onCoversNavigation(false) }
    }
    // A workout that was "Not saved" and is opened again says so, until it is changed (CP-005/US-3.AC-3, AC-7).
    val reopened = remember {
        if (existing == null) {
            keeper?.unsaved?.takeIf { it.state == UnsavedState.NotSaved }
        } else {
            keeper?.unsavedEdit?.takeIf { it.id == existing.id && it.state == UnsavedState.NotSaved }
        }
    }
    var notSavedLine by remember { mutableStateOf(reopened != null) }
    var saving by remember { mutableStateOf(false) }
    var problems by remember { mutableStateOf(emptyList<WorkoutProblem>()) }
    var failure by remember { mutableStateOf<SaveFailure?>(null) }
    var full by remember { mutableStateOf<Full?>(null) }
    var confirmingDelete by remember { mutableStateOf(false) }
    // The alert of a failed save: every reason that isn't a set's field, with today's words (CP-010/US-3.AC-4, ARCH-010 D-9).
    var alerting by remember { mutableStateOf(false) }
    // The set the screen moves to; a new value each time, so that the same set can be asked for again.
    var toSet by remember { mutableStateOf<ScrollToSet?>(null) }
    // The entry to scroll to; a new value each time, so that the same entry can be asked for again.
    var opened by remember { mutableStateOf<Opened?>(null) }
    val scope = rememberCoroutineScope()
    // On the web a text is fetched when first read. Read here, when the screen opens, the first-time line is loaded before
    // the first exercise is added, so that it doesn't grow after the first frame of an entry (FLC-042).
    val firstTime = stringResource(Res.string.workout_first_time)
    // The same for the "OK" of the alert of a failed save: read when the screen opens, so that the button has its name the moment
    // the alert is shown, also on a slow machine (a control without a name is found by the accessibility scan).
    stringResource(Res.string.alert_ok)

    // What the screen said about the workout no longer holds once it is changed.
    fun changed() {
        notSavedLine = false
        problems = emptyList()
        failure = null
        full = null
        alerting = false
    }

    fun chooseExercise(exercise: ExerciseDto) {
        // The wide layout's list is always open: a workout that can't be changed takes nothing from it (ARCH-005 Q-1, D-6).
        if (saving || locked) return
        changed()
        val entry = draft.addExercise(exercise)
        if (entry == null) full = Full.Workout
        opened = entry?.let(::Opened)
        picking = false
    }

    val noticeRequired = rememberNoticeReport()

    fun send(input: WorkoutInputDto) {
        saving = true
        scope.launch {
            try {
                if (existing == null) apiClient.createWorkout(input) else apiClient.updateWorkout(existing.id, input)
                // Saved: nothing is left to continue.
                if (kept != null) {
                    gone.value = true
                    kept.discard()
                }
                restKeeper?.workoutEnded()
                onSaved()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                noticeRequired(e)
                // The server's clock decides too (DES-001 D-8); any other refusal is unexpected.
                if (e.error?.code == ErrorCode.FUTURE_DATE) {
                    problems = listOf(WorkoutProblem.FutureDate)
                    alerting = true
                } else {
                    failure = SaveFailure.Unexpected
                }
            } catch (e: Throwable) {
                // Not only exceptions: the web's engine reports a failed request as an Error.
                failure = SaveFailure.NoConnection
            }
            saving = false
        }
    }

    fun save() {
        changed()
        draft.exercises.forEach { entry -> entry.sets.forEach { it.saveTried = true } }
        problems = draft.problems(clock.now())
        // With a wrong set the screen moves to it; every other reason is in one alert, over the set (D-9).
        alerting = problems.any { it != WorkoutProblem.InvalidSet }
        if (WorkoutProblem.InvalidSet in problems) {
            draft.exercises.flatMap { it.sets }.firstOrNull { it.repsError || it.weightError }?.let { toSet = ScrollToSet(it) }
        }
        if (problems.isEmpty()) {
            val moment = draft.performedAt()
            if (kept != null && moment != null && kept.save(draft)) {
                // The calendar comes first; the request runs in the keeper, which leaving this screen can't cancel (D-6).
                // The workout is saved: its rest ends now, not when the keeper's request ends (CP-006/US-2.AC-8).
                restKeeper?.workoutEnded()
                gone.value = true
                onSaving(moment.localDate)
            } else if (edit != null && existing != null && original != null) {
                if (moment != null && edit.saveEdit(draft, original)) {
                    gone.value = true
                    onSaving(moment.localDate)
                } else if (edit.otherEditDay(existing.id) != null) {
                    // The changes to another saved workout are saved or discarded first (CP-005/US-1.AC-10).
                    held = true
                }
            } else if (kept == null) {
                draft.toInput()?.let(::send)
            }
        }
    }

    // Both workouts stay as they are: this one goes back to what was saved.
    fun cancelOtherChanges() {
        if (existing == null) return
        val saved = savedWorkoutDraft(existing, clock.now(), timeZone)
        draft.dateTime = saved.dateTime
        draft.exercises.clear()
        draft.exercises.addAll(saved.exercises)
        otherFailed = false
        held = false
    }

    // The phone's top bar holds "Save workout" and the menu; the wide layout keeps its buttons (UXD-010 §3, PLAN-010/TASK-15).
    val barControls = if (wide) null else LocalTopBarControls.current
    if (barControls != null) {
        val saveName = ScreenLabels.SAVE_WORKOUT
        val discardWorkoutText = ScreenLabels.DISCARD_WORKOUT
        val discardChangesText = ScreenLabels.DISCARD_CHANGES
        val deleteText = ScreenLabels.DELETE_WORKOUT
        SideEffect {
            barControls.action = TopBarAction(AppIcon.Check, saveName, ::save, enabled = !saving && !locked, main = true)
            barControls.menuEnabled = !saving && !locked
            barControls.menu = buildList {
                if (kept != null) {
                    add(
                        TopBarMenuEntry(AppIcon.Close, discardWorkoutText, {
                            kept.track(draft)
                            kept.flush()
                            confirmingDiscard = true
                        }, removesForGood = true),
                    )
                }
                if (ownChanges && edit != null && !locked) {
                    add(
                        TopBarMenuEntry(AppIcon.Undo, discardChangesText, {
                            edit.trackEdit(existing.id, original!!, draft)
                            edit.flush()
                            confirmingDiscardChanges = true
                        }, removesForGood = true),
                    )
                }
                if (existing != null) add(TopBarMenuEntry(AppIcon.Bin, deleteText, { confirmingDelete = true }, removesForGood = true))
            }
        }
        DisposableEffect(barControls) {
            onDispose {
                barControls.action = null
                barControls.menu = emptyList()
            }
        }
    }

    // Going back closes what is open here, in the order of ARCH-010 D-8; each question is left as its "Cancel" leaves it.
    val deleteAsked = confirmingDelete && existing != null
    val discardChangesAsked = confirmingDiscardChanges && edit != null
    val otherChangesAsked = held && edit != null && existing != null && original != null
    val discardAsked = confirmingDiscard && kept != null
    ClosesOnBack(BackLevel.Question, deleteAsked) { confirmingDelete = false }
    ClosesOnBack(BackLevel.Question, discardChangesAsked) { confirmingDiscardChanges = false }
    ClosesOnBack(BackLevel.Question, otherChangesAsked) { cancelOtherChanges() }
    ClosesOnBack(BackLevel.Question, discardAsked) { confirmingDiscard = false }
    ClosesOnBack(BackLevel.Picker, picking && !wide) { picking = false }

    if (confirmingDelete && existing != null) {
        DeleteWorkoutConfirmation(
            apiClient,
            existing,
            onDeleted = {
                // The workout and its unsaved changes are gone: leaving the screen keeps nothing (CP-005/BR-1).
                gone.value = true
                onDeleted()
            },
            onCancel = { confirmingDelete = false },
        )
        return
    }

    if (confirmingDiscardChanges && edit != null) {
        DiscardChangesConfirmation(
            draft,
            onDiscard = {
                gone.value = true
                edit.discardEdit()
                onDiscarded()
            },
            onCancel = { confirmingDiscardChanges = false },
        )
        return
    }

    // The question is above the workout, which stays as it is on screen (CP-005/US-1.AC-10).
    if (held && edit != null && existing != null && original != null) {
        OtherChangesQuestion(
            edit.otherEditDay(existing.id),
            otherFailed,
            onSave = {
                scope.launch {
                    if (edit.saveOtherEdit(timeZone)) {
                        otherFailed = false
                        held = false
                        edit.trackEdit(existing.id, original, draft)
                    } else {
                        otherFailed = true
                    }
                }
            },
            onDiscard = {
                edit.discardEdit()
                otherFailed = false
                held = false
                edit.trackEdit(existing.id, original, draft)
            },
            onCancel = ::cancelOtherChanges,
        )
    }

    if (confirmingDiscard && kept != null) {
        DiscardWorkoutConfirmation(
            draft,
            onDiscard = {
                gone.value = true
                kept.discard()
                restKeeper?.workoutEnded()
                onDiscarded()
            },
            onCancel = { confirmingDiscard = false },
        )
        return
    }

    // The alert stands over the workout and over the set the screen moved to (D-9). A saved workout without exercises also offers
    // "Delete workout instead", which leads to the question of today (CP-001/US-10.AC-3).
    if (alerting) {
        val messages = problems.filter { it != WorkoutProblem.InvalidSet }.map { problemText(it) }
        val deleteInstead = existing != null && WorkoutProblem.NoExercises in problems
        AppAlert(
            AlertSpec(
                messages,
                onOk = {
                    alerting = false
                    problems = emptyList()
                },
                extra = if (deleteInstead) {
                    AlertExtra(ScreenLabels.DELETE_WORKOUT_INSTEAD) {
                        alerting = false
                        problems = emptyList()
                        confirmingDelete = true
                    }
                } else {
                    null
                },
            ),
        )
    }

    val restShown = restKeeper != null && restOffered && restKeeper.timerOn
    // The explanation and then the phone's question, when the timer is on in a current workout and nobody was asked (CP-006/US-5.AC-3).
    if (restKeeper != null) {
        LaunchedEffect(restKeeper, restShown, restKeeper.alertState) { if (restShown) restKeeper.askIfNeeded() }
        if (restKeeper.explaining) {
            NotificationsExplanation(onContinue = { restKeeper.continueExplanation() })
            return
        }
    }
    if (picking && !wide) {
        // The bar of an over rest stands at the bottom of the picker; choosing it returns to the workout (UXD-006 §3, §4).
        ExercisePicker(apiClient, onChoose = { chosen -> chooseExercise(chosen) }, onClose = { picking = false })
        if (restKeeper != null && restShown) BottomStrip { RestOverBar(restKeeper, onOpen = { picking = false }) }
        return
    }

    // Whether the rest row is in sight; when it is not, the bar at the bottom stands in for it (UXD-006 §3).
    val restSight = remember { RestSight() }

    // The row stands under a set of an exercise of this workout; without one (its exercise was removed) the bar stands in for it.
    fun rowExists(): Boolean {
        val rest = restKeeper?.rest ?: return false
        return rest.workoutId == draft.id && draft.exercises.any { it.exercise.id == rest.exerciseId && it.sets.isNotEmpty() }
    }
    val restBar: @Composable (Modifier) -> Unit = { modifier ->
        if (restKeeper != null && restShown) RestBar(restKeeper, restSight, rowExists(), modifier)
    }
    val restCard: @Composable (Modifier) -> Unit = { modifier ->
        if (restKeeper != null && restOffered) {
            RestTimerCard(
                restKeeper.timerOn,
                { restKeeper.setTimer(!restKeeper.timerOn) },
                modifier,
                restKeeper.alertState,
                restKeeper::openSettings,
            )
        }
    }
    val topMessages: @Composable () -> Unit = {
        if (notSavedLine) {
            // For a date only the server refused, the existing message about the date instead (ARCH-005 §3.2).
            if (reopened?.errorCode == ErrorCode.FUTURE_DATE.name) {
                ProblemMessage(WorkoutProblem.FutureDate)
            } else {
                Message(Res.string.workout_error_not_saved, isError = true)
            }
        }
        if (ownChanges) Message(ScreenLabels.THIS_WORKOUT_HAS_UNSAVED_CHANGES, isError = false)
        val dateField: @Composable (Modifier) -> Unit = { modifier ->
            LabelledField(
                ScreenLabels.DATE_AND_TIME,
                draft.dateTime,
                {
                    draft.dateTime = it
                    changed()
                },
                KeyboardType.Text,
                modifier = modifier,
                enabled = !locked,
                readable = true,
            )
        }
        if (wide && restKeeper != null && restOffered) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                dateField(Modifier.weight(1f))
                restCard(Modifier.width(WideRestCardWidth))
            }
        } else {
            dateField(Modifier)
        }
        // On phones under "Date and time"; in the wide layout it stands next to the date, above (UXD-006 §3).
        if (!wide) restCard(Modifier)
    }
    // The times between sets stand in a saved workout only, worked out here from the set times (ARCH-006 D-7, CP-006/US-7).
    val timesShown = if (existing != null) draft.timesBetweenSetsShown() else null
    val entryView: @Composable (ExerciseDraft) -> Unit = { entry ->
        ExerciseEntry(
            entry,
            timesBetween = timesShown?.getOrNull(draft.exercises.indexOf(entry)).orEmpty(),
            previous = previous(apiClient, draft, entry, excludeWorkoutId),
            firstTime = firstTime,
            opened = opened?.takeIf { it.entry === entry },
            toSet = toSet?.takeIf { request -> entry.sets.any { it === request.set } },
            full = (full as? Full.Exercise)?.entry === entry,
            // The rest time stands next to the exercise only in a current workout with the rest timer on (CP-006/US-6.AC-9).
            restTime = if (restKeeper != null && restOffered && restKeeper.timerOn) restKeeper.restTimeOf(entry.exercise.id) else null,
            onRestTime = { seconds -> restKeeper?.setRestTime(entry.exercise.id, seconds) },
            restSlot = if (restKeeper != null && restOffered && restKeeper.timerOn) {
                { number -> RestRowSlot(restKeeper, restSight, draft.id, entry.exercise.id, number, entry.sets.size) }
            } else {
                null
            },
            onChange = ::changed,
            // A set marked as a drop while it is empty: the rest ends (ARCH-006 D-1, CP-006/US-2.AC-7).
            onDropMarked = { number -> restKeeper?.dropMarked(draft.id, entry.exercise.id, number) },
            enabled = !saving && !locked,
            onRemoveSet = { set ->
                changed()
                val number = entry.sets.indexOf(set) + 1
                entry.removeSet(set)
                // The row of a rest after a set below stays under its set (UXD-006 §5); the rest itself goes on.
                restKeeper?.setRemoved(draft.id, entry.exercise.id, number)
            },
            onRemove = {
                changed()
                draft.exercises.remove(entry)
            },
            // Leaving a field of the last set may add the next one; the focus and the scroll position stay (CP-005/US-2).
            onLeaveSet = { set ->
                // A set of a new workout is finished once, here (ARCH-006 D-2); a saved workout has no rest timer (CP-006/BR-1).
                // Not while a question stands in the place of the screen (discard, delete): the field loses its focus as the screen goes.
                val questionAsked = confirmingDiscard || confirmingDiscardChanges || confirmingDelete
                if (!questionAsked) finishSetAndStartRest(entry, set)
                // Not while the workout is being left by going back: the field loses its focus as the screen goes.
                if (backOrder?.leaving != true && !questionAsked && draft.addNextSet(entry, set)) changed()
                // A field was left: what was entered is written at once (ARCH-005 D-5).
                kept?.let {
                    it.track(draft)
                    it.flush()
                }
            },
            onAddSet = {
                changed()
                if (draft.addSet(entry)) opened = Opened(entry) else full = Full.Exercise(entry)
            },
        )
    }
    val discardWorkout: @Composable () -> Unit = {
        if (kept != null && barControls == null) {
            DiscardButton(ScreenLabels.DISCARD_WORKOUT) {
                kept.track(draft)
                kept.flush()
                confirmingDiscard = true
            }
        }
    }
    val messages: @Composable () -> Unit = {
        when (failure) {
            SaveFailure.NoConnection -> Message(Res.string.workout_error_not_saved, isError = true)
            SaveFailure.Unexpected -> Message(Res.string.auth_error_unexpected, isError = true)
            null -> Unit
        }
    }
    val savedWorkoutButtons: @Composable () -> Unit = {
        if (ownChanges && edit != null && !locked && barControls == null) {
            DiscardButton(ScreenLabels.DISCARD_CHANGES) {
                edit.trackEdit(existing!!.id, original!!, draft)
                edit.flush()
                confirmingDiscardChanges = true
            }
        }
        if (existing != null) {
            if (barControls == null) {
                TextButton(ScreenLabels.DELETE_WORKOUT, enabled = !saving && !locked) { confirmingDelete = true }
            }
        }
    }
    val saveButton: @Composable () -> Unit = { PrimaryButton(ScreenLabels.SAVE_WORKOUT, enabled = !saving && !locked, onClick = ::save) }

    if (wide) {
        // The wide layout (ARCH-005 D-9): the exercise cards in two columns, left to right, then down, and the exercise list as a
        // column of 304 dp at the right, always open, with its own scrolling. The draft is the same one as the phone's.
        Row(Modifier.fillMaxWidth().height(LocalViewportHeight.current), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    topMessages()
                    if (full == Full.Workout) Message(Res.string.workout_error_too_many_exercises, isError = true)
                    draft.exercises.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            pair.forEach { entry -> Box(Modifier.weight(1f)) { key(entry) { entryView(entry) } } }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    messages()
                    savedWorkoutButtons()
                }
                // The bar of the rest, 440 dp wide at the bottom right, above the buttons (UXD-006 §3).
                if (restShown && restKeeper.rest != null && restSight.outOfSight(rowExists())) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        restBar(Modifier.widthIn(max = WideRestBarWidth))
                    }
                }
                // The buttons at the bottom right of the workout, outside the scrolling (UXD-005 §3).
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Each button has its own width: both fill the width they are given.
                    if (kept != null) Box(Modifier.width(WideButtonWidth)) { discardWorkout() }
                    Box(Modifier.width(WideButtonWidth)) { saveButton() }
                }
            }
            Column(Modifier.width(WideListWidth).fillMaxHeight().verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                CardTitle(ScreenLabels.ADD_EXERCISE)
                ExercisePicker(
                    apiClient,
                    onChoose = { chosen -> chooseExercise(chosen) },
                    onClose = null,
                    compact = true,
                    enabled =
                    !saving && !locked,
                )
            }
        }
        return
    }

    topMessages()
    draft.exercises.forEach { entry -> key(entry) { entryView(entry) } }
    AddExercise(full = full == Full.Workout, enabled = !saving && !locked) { picking = true }
    discardWorkout()
    messages()
    // "Save workout" stays in a bar at the bottom while the screen scrolls (UXD-002 §3).
    // On phones "Save workout" is the check mark of the top bar; only the bar of the rest stands at the bottom.
    if (barControls != null) BottomStrip { restBar(Modifier) } else BottomBar(above = { restBar(Modifier) }, content = saveButton)
    savedWorkoutButtons()
}

/** The width of the "Rest timer" card next to the date in the wide workout screen (UXD-006 §3). */
private val WideRestCardWidth = 240.dp

/** The width of the bar of the rest at the bottom right of the wide workout screen (UXD-006-theme `rest_timer.row.wide_bar_width`). */
private val WideRestBarWidth = AppTheme.restTimerRowWideBarWidth

/** The width of the exercise list in the wide workout screen (ARCH-005 D-9). */
private val WideListWidth = 304.dp

/** The width of "Discard workout" and "Save workout" at the bottom right of the wide workout screen. */
private val WideButtonWidth = 200.dp

/**
 * The previous performance of [entry]'s exercise for the workout's date (SPEC-001/BR-3, getPreviousPerformance), fetched when
 * the exercise is added and again when the date changes. [excludeWorkoutId] is the workout being edited (US-5.AC-4).
 */
@Composable
private fun previous(apiClient: FitnessApiClient, draft: WorkoutDraft, entry: ExerciseDraft, excludeWorkoutId: String?): PreviousState {
    var state by remember(entry) { mutableStateOf<PreviousState>(PreviousState.Loading) }
    val before = draft.performedAt()?.toString()
    LaunchedEffect(entry, before) {
        // What was shown was for another date.
        state = PreviousState.Loading
        val performedAt = draft.performedAt() ?: return@LaunchedEffect
        try {
            val result = apiClient.getPreviousPerformance(entry.exercise.id, performedAt, excludeWorkoutId)
            state = result.previous?.let(PreviousState::Found) ?: PreviousState.FirstTime
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // SA-2: DES-001 maps no message to this failure, so its catch-all.
            state = PreviousState.Failed
        }
    }
    return state
}

private sealed interface PreviousState {
    data object Loading : PreviousState

    data object FirstTime : PreviousState

    data object Failed : PreviousState

    class Found(val performance: PreviousPerformanceDto) : PreviousState
}

/** The text of a set, as on the calendar (ARCH-005 D-4): "5 × 105", "8 reps". */
private fun previousCellText(set: SetDto): String = setText(set.reps, set.weightKg)

internal val MONTH_NAMES =
    listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

/** "<day> <month>", for example "8 March" (DES-001 §3.2). */
private fun previousDate(date: LocalDate) = "${date.day} ${MONTH_NAMES[date.month.ordinal]}"

/** Set once the workout was saved or discarded: leaving the screen then keeps nothing. Not state: nothing is drawn from it. */
private class Gone {
    var value = false
}

private enum class SaveFailure { NoConnection, Unexpected }

/** What is full: the workout (40 exercises) or one of its entries (50 sets). */
private sealed interface Full {
    data object Workout : Full

    class Exercise(val entry: ExerciseDraft) : Full
}

/** Not a data class: each request to move to a set is a new one. */
private class ScrollToSet(val set: SetDraft)

/** Not a data class: each request to show an entry is a new one. */
private class Opened(val entry: ExerciseDraft)

/** "Add exercise", with the message of a refused one, which is scrolled into view: the user comes back from the picker. */
@Composable
private fun AddExercise(full: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(full) {
        if (full) {
            withFrameNanos {}
            requester.bringIntoView()
        }
    }
    Column(modifier = Modifier.fillMaxWidth().bringIntoViewRequester(requester)) {
        if (full) Message(Res.string.workout_error_too_many_exercises, isError = true)
        PlusButton(ScreenLabels.ADD_EXERCISE, enabled = enabled, onClick = onClick)
    }
}

/** An exercise's name, its sets and "Add set to <name>", which is scrolled into view when the entry is [opened]. */
@Composable
private fun ExerciseEntry(
    entry: ExerciseDraft,
    timesBetween: List<String?>,
    previous: PreviousState,
    firstTime: String,
    opened: Opened?,
    toSet: ScrollToSet?,
    full: Boolean,
    restTime: Int?,
    onRestTime: (Int) -> Unit,
    restSlot: (@Composable (Int) -> Unit)?,
    onChange: () -> Unit,
    onDropMarked: (Int) -> Unit,
    onRemove: (() -> Unit)?,
    enabled: Boolean,
    onRemoveSet: ((SetDraft) -> Unit)?,
    onLeaveSet: (SetDraft) -> Unit,
    onAddSet: () -> Unit,
) {
    val name = entry.exercise.name
    val addSet = remember { BringIntoViewRequester() }
    LaunchedEffect(opened) {
        if (opened != null) {
            // After the new row has been laid out.
            withFrameNanos {}
            addSet.bringIntoView()
        }
    }
    // Closed again when the rest time goes away, as when the rest timer is turned off.
    var changingRest by remember(restTime == null) { mutableStateOf(false) }
    Card {
        if (restTime == null) {
            CardTitle(name)
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) { CardTitle(name) }
                RestTimeChip(name, restTime) { changingRest = !changingRest }
            }
            if (changingRest) RestTimeChangeRow(name, restTime, onRestTime)
        }
        if (onRemove != null) TextButton(ScreenLabels.remove(name), enabled = enabled, onClick = onRemove)
        // The place is as tall as the first-time line needs at this width, in every state, so that the controls below don't move
        // when the answer arrives (FLC-042). What only keeps the place is not in the accessibility tree.
        Box(Modifier.fillMaxWidth()) {
            PreviousColumn { PreviousText(firstTime, Modifier.alpha(0f).clearAndSetSemantics {}) }
            when (previous) {
                PreviousState.Loading -> Unit

                PreviousState.Failed -> Message(Res.string.auth_error_unexpected, isError = true)

                // The line stays in the previous-performance column, and wraps there (DES-002 §3.2, D-8).
                PreviousState.FirstTime -> PreviousColumn { Message(firstTime, isError = false) }

                is PreviousState.Found -> PreviousColumn { PreviousText(previousDate(previous.performance.performedAt.dateTime.date)) }
            }
        }
        SetColumnHeadings(entry.exercise.bodyweight)
        // A row per set number up to the longer of the two: a previous set with no set entered yet shows alone (US-5.AC-1).
        val previousSets = (previous as? PreviousState.Found)?.performance?.sets.orEmpty()
        repeat(maxOf(entry.sets.size, previousSets.size)) { index ->
            val set = entry.sets.getOrNull(index)
            if (set != null) {
                // The time since the set before stands above the set; for a first set, under the headings (UXD-006 §3).
                timesBetween.getOrNull(index)?.let { TimeBetweenSets(it) }
                SetRow(
                    name,
                    index + 1,
                    set,
                    previousSets.getOrNull(index),
                    onChange,
                    onDropMarked,
                    { onLeaveSet(set) },
                    enabled,
                    onRemoveSet?.takeIf {
                        enabled
                    }?.let { remove -> { remove(set) } },
                    nextIsDrop = entry.sets.getOrNull(index + 1)?.drop == true,
                    toSet = toSet?.takeIf { it.set === set },
                )
                // The row stands under the set that started the rest (UXD-006 §5); its own scope reads the rest.
                restSlot?.invoke(index + 1)
            } else {
                // A previous set with no set entered yet: its cell alone, in the first column.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(COLUMN_GAP),
                ) {
                    SetNumber(index + 1)
                    PreviousCell(index + 1, previousSets[index], Modifier.weight(1f))
                    Spacer(Modifier.weight(1f))
                    Spacer(Modifier.weight(1f))
                    Spacer(Modifier.width(DROP_WIDTH))
                }
            }
        }
        if (full) Message(Res.string.workout_error_too_many_sets, isError = true)
        Column(modifier = Modifier.bringIntoViewRequester(addSet)) {
            PlusButton("Add set", accessibilityLabel = ScreenLabels.addSet(name), onClick = onAddSet)
        }
    }
}

/** The width of the set number that starts a row. */
private val NUMBER_WIDTH = 20.dp

/** The width of the slot at the end of a set row that holds "Drop"; set 1 leaves it empty so that the fields line up. */
private val DROP_WIDTH = 64.dp

/** Half the height of a set number's digits, plus a little air: the line to the set above stops this far from the middle of a number. */
private val NUMBER_CLEARANCE = 12.dp

/** The gap between the three columns of a set row. */
private val COLUMN_GAP = 8.dp

/** The time since the set before (ARCH-006 §3.2): one small line above the set it belongs to. */
@Composable
private fun TimeBetweenSets(text: String) {
    BasicText(text, modifier = Modifier.padding(start = NUMBER_WIDTH), style = AppTheme.small.toTextStyle(AppTheme.textSecondary))
}

/** A previous-performance text, in the secondary text colour; it wraps to a second line instead of being clipped (D-8). */
@Composable
private fun PreviousText(text: String, modifier: Modifier = Modifier) {
    BasicText(text, modifier = modifier, style = AppTheme.body.toTextStyle(AppTheme.textSecondary))
}

/** The width of the previous-performance column: one of the three equal columns of a set row, with the others left empty. */
@Composable
private fun PreviousColumn(content: @Composable () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(COLUMN_GAP)) {
        Spacer(Modifier.width(NUMBER_WIDTH))
        Box(Modifier.weight(1f)) { content() }
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.width(DROP_WIDTH))
    }
}

/** The headings "Previous", "Reps" and "kg" over the three columns, hidden from the accessibility tree. */
@Composable
private fun SetColumnHeadings(bodyweight: Boolean) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(COLUMN_GAP)) {
        Spacer(Modifier.width(NUMBER_WIDTH))
        ColumnHeading("Previous", Modifier.weight(1f))
        ColumnHeading("Reps", Modifier.weight(1f))
        ColumnHeading(if (bodyweight) "+ kg" else "kg", Modifier.weight(1f))
        Spacer(Modifier.width(DROP_WIDTH))
    }
}

/** The number of a set; the fields carry it in their names. */
@Composable
private fun SetNumber(number: Int) {
    BasicText(
        number.toString(),
        modifier = Modifier.width(NUMBER_WIDTH).clearAndSetSemantics {},
        style = AppTheme.bodyStrong.toTextStyle(AppTheme.textMuted),
    )
}

/** The cell of set [number]'s previous performance; empty when there is none. */
@Composable
private fun PreviousCell(number: Int, previous: SetDto?, modifier: Modifier) {
    PreviousText(
        previous?.let(::previousCellText).orEmpty(),
        modifier.semantics { contentDescription = ScreenLabels.previousOfSet(number) },
    )
}

/** A modifier that calls [onLeave] when the field it is on loses the focus it had. */
@Composable
private fun leaveWhenFocusLost(onLeave: () -> Unit): Modifier {
    var hadFocus by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(onLeave)
    return Modifier.onFocusChanged {
        if (hadFocus && !it.hasFocus) latest()
        hadFocus = it.hasFocus
    }
}

@Composable
private fun SetRow(
    exerciseName: String,
    number: Int,
    set: SetDraft,
    previous: SetDto?,
    onChange: () -> Unit,
    onDropMarked: (Int) -> Unit,
    onLeave: () -> Unit,
    enabled: Boolean,
    onRemove: (() -> Unit)?,
    nextIsDrop: Boolean,
    toSet: ScrollToSet?,
) {
    val leave = leaveWhenFocusLost(onLeave)
    // A save was refused for this set: the screen moves to it and to its message (CP-010/US-3.AC-2, ARCH-010 D-9).
    val inSight = remember { BringIntoViewRequester() }
    LaunchedEffect(toSet) {
        if (toSet != null) {
            // After the message has been laid out.
            withFrameNanos {}
            inSight.bringIntoView()
        }
    }
    val lineColour = AppTheme.accent
    // The height of the row proper: the number is centred in it. What follows the row (the remove button, the field messages) lies
    // between this number and the next one, and the line crosses it.
    var rowHeight by remember { mutableStateOf(0) }
    Column(
        modifier = Modifier.fillMaxWidth().bringIntoViewRequester(inSight).drawBehind {
            // A drop's number is joined to the number above by a line in the accent colour (UXD-005 §3): from the middle of the
            // number above, through the gap and whatever lies between, to this number; the digits themselves are left clear.
            val x = NUMBER_WIDTH.toPx() / 2
            val centre = rowHeight / 2f
            val clear = NUMBER_CLEARANCE.toPx()
            val stroke = 2.dp.toPx()
            if (set.drop) drawLine(lineColour, Offset(x, -COLUMN_GAP.toPx()), Offset(x, centre - clear), stroke)
            if (nextIsDrop) drawLine(lineColour, Offset(x, centre + clear), Offset(x, size.height + COLUMN_GAP.toPx()), stroke)
        },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().onSizeChanged { rowHeight = it.height },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(COLUMN_GAP),
        ) {
            SetNumber(number)
            PreviousCell(number, previous, Modifier.weight(1f))
            LabelledField(
                ScreenLabels.reps(exerciseName, number),
                set.reps,
                {
                    set.reps = it
                    onChange()
                },
                KeyboardType.Number,
                modifier = Modifier.weight(1f).then(leave),
                errorMessage = if (set.repsError) stringResource(Res.string.workout_error_reps) else null,
                drawCaption = false,
                enabled = enabled,
                readable = true,
                leaveOnDone = true,
            )
            LabelledField(
                if (set.bodyweight) ScreenLabels.addedWeight(exerciseName, number) else ScreenLabels.weight(exerciseName, number),
                set.weight,
                {
                    set.weight = it
                    onChange()
                },
                KeyboardType.Decimal,
                modifier = Modifier.weight(1f).then(leave),
                errorMessage = if (set.weightError) stringResource(Res.string.workout_error_weight) else null,
                drawCaption = false,
                enabled = enabled,
                readable = true,
                leaveOnDone = true,
            )
            // From set 2 on (CP-005/BR-5, US-5.AC-4); set 1 keeps the slot empty.
            if (number >= 2) {
                DropButton(ScreenLabels.dropOf(exerciseName, number), set.drop, enabled) {
                    set.drop = !set.drop
                    // Only the mark on an empty set ends the rest; a finished set's mark changes no rest (CP-006/US-2.AC-7).
                    if (set.drop && set.isEmpty) onDropMarked(number)
                    onChange()
                }
            } else {
                Spacer(Modifier.width(DROP_WIDTH))
            }
        }
        if (onRemove != null) TextButton(ScreenLabels.removeSet(exerciseName, number), onClick = onRemove)
        if (set.repsError) Message(Res.string.workout_error_reps, isError = true)
        if (set.weightError) Message(Res.string.workout_error_weight, isError = true)
    }
}

/** "Drop", a button that is on or off: on, it has a 2 dp accent border (UXD-005 §3); the on state is also in the accessibility tree. */
@Composable
private fun DropButton(label: String, on: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    val shape = RoundedCornerShape(AppTheme.cornerSmall)
    var focused by remember { mutableStateOf(false) }
    val focusColour = AppTheme.focus
    Box(
        modifier = Modifier
            .width(DROP_WIDTH)
            .drawBehind {
                // The keyboard focus ring: 2 dp in the focus colour, just outside the button.
                if (focused) {
                    val outset = 3.dp.toPx()
                    drawRoundRect(
                        focusColour,
                        Offset(-outset, -outset),
                        Size(size.width + 2 * outset, size.height + 2 * outset),
                        CornerRadius(AppTheme.cornerSmall.toPx() + outset),
                        style = Stroke(2.dp.toPx()),
                    )
                }
            }
            .heightIn(min = AppTheme.touchTargetMin)
            .clip(shape)
            .background(AppTheme.surfaceRaised, shape)
            .border(if (on) 2.dp else 1.dp, if (on) AppTheme.accent else AppTheme.border, shape)
            // Not `toggleable`: pressing it must not take the focus from the field being edited, or leaving that field would add
            // the next set under the set the user is marking (CP-005/US-2). The keyboard still reaches it through the focus.
            .onKeyEvent { event ->
                val toggles = event.key == Key.Enter || event.key == Key.Spacebar
                if (enabled && toggles && event.type == KeyEventType.KeyUp) onToggle()
                toggles
            }
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .pointerInput(on, enabled) { detectTapGestures { if (enabled) onToggle() } }
            .semantics {
                switchLabel(label, on)
                role = Role.Switch
                toggleableState = if (on) ToggleableState.On else ToggleableState.Off
                if (!enabled) disabled()
                onClick {
                    if (enabled) onToggle()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText("Drop", style = AppTheme.bodyStrong.toTextStyle(if (on) AppTheme.accent else AppTheme.text))
    }
}

/**
 * "Discard workout" in the error colour (UXD-005 §3). Pressing it must not take the focus from the field being edited, or leaving
 * that field would add the next set under it and move the button away from the press (CP-005/US-2), as with [DropButton]. The
 * keyboard still reaches it through the focus.
 */
@Composable
private fun DiscardButton(text: String, onClick: () -> Unit) {
    val latest by rememberUpdatedState(onClick)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppTheme.touchTargetMin)
            .onKeyEvent { event ->
                val presses = event.key == Key.Enter || event.key == Key.Spacebar
                if (presses && event.type == KeyEventType.KeyUp) latest()
                presses
            }
            .focusable()
            .pointerInput(Unit) { detectTapGestures { latest() } }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick {
                    latest()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = AppTheme.bodyStrong.toTextStyle(AppTheme.error))
    }
}

@Composable
private fun ProblemMessage(problem: WorkoutProblem) {
    // Said at the set's fields.
    if (problem != WorkoutProblem.InvalidSet) Message(problemText(problem), isError = true)
}

/** Today's words for a reason not to save (the alert and the line of a workout that was not saved); a set's own error has none here. */
@Composable
private fun problemText(problem: WorkoutProblem): String = when (problem) {
    // DES-001 maps no message to a text that is not a date and time: its catch-all (standing answer SA-2).
    WorkoutProblem.InvalidDateTime -> stringResource(Res.string.auth_error_unexpected)

    WorkoutProblem.FutureDate -> stringResource(Res.string.workout_error_future_date)

    WorkoutProblem.NoExercises -> stringResource(Res.string.workout_error_no_exercises)

    is WorkoutProblem.NoSets -> stringResource(Res.string.workout_error_no_sets, problem.exerciseName)

    WorkoutProblem.InvalidSet -> ""
}
