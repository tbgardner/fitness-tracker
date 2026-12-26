package io.github.tbgardner.fitness.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    // PLAN-004/TASK-33: the provider sign-in's browser sheet (ARCH-004 D-7); it lives as long as the activity.
    private val sheet = CustomTabSheet(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // DES-002 D-3: dark only, whatever the device's setting: light icons on the status and navigation bars.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent { MobileApp(sheet) }
    }

    // The activity is singleTask: the callback fiare://auth/callback of the Custom Tab arrives here.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        sheet.onNewIntent(intent)
    }

    override fun onPause() {
        sheet.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        sheet.onResume()
    }
}
