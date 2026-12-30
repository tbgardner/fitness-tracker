package io.github.tbgardner.fitness.app.rest

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * The alarm's receiver (ARCH-006 D-3): not exported, so no other app can start it. It shows the alert from the exercise's name that
 * the alarm carries; it reads neither the store nor the network.
 */
class RestAlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val name = intent.getStringExtra(REST_EXERCISE_EXTRA) ?: return
        RestAlertDelivery(SystemAlertPlatform(context), { AppOnScreen.value }).deliver(name)
    }
}
