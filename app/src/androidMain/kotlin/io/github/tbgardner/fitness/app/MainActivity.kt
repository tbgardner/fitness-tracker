package io.github.tbgardner.fitness.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import io.github.tbgardner.fitness.app.rest.AndroidRestAlert
import io.github.tbgardner.fitness.app.rest.AppOnScreen
import io.github.tbgardner.fitness.app.rest.NotificationAsker
import io.github.tbgardner.fitness.app.rest.OPEN_WORKOUT_ACTION
import io.github.tbgardner.fitness.app.rest.OpenWorkoutRequest
import io.github.tbgardner.fitness.app.rest.SystemAlertPlatform
import io.github.tbgardner.fitness.app.ui.KeepKeyboardClosed
import io.github.tbgardner.fitness.shared.rest.DeviceTimerStore
import kotlinx.coroutines.CompletableDeferred

class MainActivity : ComponentActivity() {
    // PLAN-004/TASK-33: the provider sign-in's browser sheet (ARCH-004 D-7); it lives as long as the activity.
    private val sheet = CustomTabSheet(this)

    // PLAN-006/TASK-31 (ARCH-006 D-3, D-4): the phone's question for POST_NOTIFICATIONS (Android 13 and later) and its answer.
    private var question: CompletableDeferred<Boolean>? = null
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { question?.complete(it) }

    // The tap on a rest alert (ARCH-006 D-3): the shell opens the workout when it is shown, also after a cold start.
    private val openWorkout = OpenWorkoutRequest()
    private val restAlert by lazy {
        AndroidRestAlert(
            SystemAlertPlatform(this),
            NotificationAsker {
                val answer = CompletableDeferred<Boolean>().also { question = it }
                permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                answer.await()
            },
            DeviceTimerStore(applicationContext),
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // DES-002 D-3: dark only, whatever the device's setting: light icons on the status and navigation bars.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        // A new activity only: a recreated one still has the intent of the first start.
        if (savedInstanceState == null && intent?.action == OPEN_WORKOUT_ACTION) openWorkout.request()
        setContent {
            KeepKeyboardClosed()
            MobileApp(sheet, restAlert, openWorkout)
        }
    }

    // The activity is singleTask: the callback fiare://auth/callback of the Custom Tab arrives here.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // The tap on a rest alert only brings the app to the front; it is not the provider sign-in's callback (ARCH-006 §9).
        if (intent.action == OPEN_WORKOUT_ACTION) openWorkout.request() else sheet.onNewIntent(intent)
    }

    override fun onPause() {
        AppOnScreen.value = false
        sheet.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        AppOnScreen.value = true
        sheet.onResume()
    }
}
