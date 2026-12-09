package io.github.tbgardner.fitness.app.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.calendar.CalendarScreen
import io.github.tbgardner.fitness.app.calendar.OpenedWorkout
import io.github.tbgardner.fitness.app.prs.PrDashboardScreen
import io.github.tbgardner.fitness.app.ui.PrimaryButton
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.ScreenTab
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.workouts.LogWorkoutScreen
import io.github.tbgardner.fitness.shared.api.FitnessApiClient

/** The signed-in screens, by their names in DES-001 §3.2. */
private enum class HomeScreen(val label: String) {
    Calendar(ScreenLabels.CALENDAR),
    Prs(ScreenLabels.PRS),
    Profile(ScreenLabels.PROFILE),
}

/**
 * The app's navigation shell, shown only while the session is signed in (DES-001 §3.1 "Session"): the names of the screens,
 * "Log out" (SPEC-001/US-2.AC-3) and the chosen screen, the calendar first. It keeps no back stack, so nothing of a session
 * can be navigated back to once it has ended. The calendar offers "Log workout" and opens a workout of its days; the PR
 * dashboard lists the user's PRs. Saving a workout returns to the calendar; choosing a screen's
 * name leaves the workout being logged.
 * The confirmation of account deletion, started on the profile, is shown alone until it is cancelled or accepted.
 */
@Composable
internal fun SignedInShell(apiClient: FitnessApiClient, onSignOut: () -> Unit) {
    var shown by remember { mutableStateOf(HomeScreen.Calendar) }
    var loggingWorkout by remember { mutableStateOf(false) }
    var openedWorkout by remember { mutableStateOf<String?>(null) }
    var emailToDelete by remember { mutableStateOf<String?>(null) }
    emailToDelete?.let { email ->
        DeleteAccountConfirmation(apiClient, email, onDeleted = onSignOut, onCancel = { emailToDelete = null })
        return
    }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HomeScreen.entries.forEach { screen ->
            ScreenTab(screen.label, selected = screen == shown, modifier = Modifier.weight(1f)) {
                shown = screen
                loggingWorkout = false
                openedWorkout = null
            }
        }
    }
    TextButton(ScreenLabels.LOG_OUT, onClick = onSignOut)
    when (shown) {
        HomeScreen.Calendar ->
            if (loggingWorkout) {
                LogWorkoutScreen(apiClient, onSaved = { loggingWorkout = false })
            } else if (openedWorkout != null) {
                OpenedWorkout(apiClient, openedWorkout!!, onSaved = { openedWorkout = null })
            } else {
                PrimaryButton(ScreenLabels.LOG_WORKOUT, enabled = true) { loggingWorkout = true }
                CalendarScreen(apiClient, onOpenWorkout = { openedWorkout = it })
            }
        HomeScreen.Prs -> PrDashboardScreen(apiClient)
        HomeScreen.Profile -> ProfileScreen(apiClient, onDeleteAccount = { emailToDelete = it }, onAccountGone = onSignOut)
    }
}
