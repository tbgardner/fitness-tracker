package io.github.tbgardner.fitness.app.rest

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import io.github.tbgardner.fitness.app.MainActivity
import io.github.tbgardner.fitness.app.R

/** The action of the tap's intent: "open the workout". The intent has no data and no extras (ARCH-006 §9). */
internal const val OPEN_WORKOUT_ACTION = "io.github.tbgardner.fitness.OPEN_WORKOUT"

internal const val REST_EXERCISE_EXTRA = "exercise"
private const val CHANNEL_ID = "rest_timer"
private const val CHANNEL_NAME = "Rest timer"
private const val ALERT_ID = 1
private const val VIBRATION_MILLIS = 300L

/** The real phone behind [AlertPlatform]. Not covered by unit tests: the rules it applies are in [AndroidRestAlert]. */
internal class SystemAlertPlatform(context: Context) : AlertPlatform {
    private val context = context.applicationContext
    private val alarms = this.context.getSystemService(AlarmManager::class.java)
    private val notifications = this.context.getSystemService(NotificationManager::class.java)

    override val sdk: Int = Build.VERSION.SDK_INT

    override fun notificationsEnabled(): Boolean {
        val permitted = sdk < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return permitted && notifications.areNotificationsEnabled()
    }

    override fun canScheduleExact(): Boolean = sdk < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    // The receiver is named, not exported; the exercise's name is all it gets.
    private fun alarmIntent(exerciseName: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, RestAlertReceiver::class.java).putExtra(REST_EXERCISE_EXTRA, exerciseName),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    override fun setExact(atMillis: Long, exerciseName: String) {
        try {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, alarmIntent(exerciseName))
        } catch (e: SecurityException) {
            // The permission went between the check and the call: late is better than none.
            setWindow(atMillis, AndroidRestAlert.WINDOW_MILLIS, exerciseName)
        }
    }

    override fun setWindow(atMillis: Long, lengthMillis: Long, exerciseName: String) {
        alarms.setWindow(AlarmManager.RTC_WAKEUP, atMillis, lengthMillis, alarmIntent(exerciseName))
    }

    override fun cancelAlarm() {
        alarms.cancel(alarmIntent(""))
    }

    override fun cancelShown() = notifications.cancel(ALERT_ID)

    override fun showAlert(exerciseName: String) {
        // High importance: the phone's standard sound and vibration; visible on the lock screen.
        val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH)
        channel.lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        notifications.createNotificationChannel(channel)
        // The tap's intent: the activity by name, no data (the provider sign-in's callback check never takes it).
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).setAction(OPEN_WORKOUT_ACTION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val alert = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Rest over")
            .setContentText(exerciseName)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        // One alert: the next one replaces it.
        notifications.notify(ALERT_ID, alert)
    }

    override fun openNotificationSettings() = start(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    )

    override fun openExactAlarmSettings() {
        if (sdk < Build.VERSION_CODES.S) return openNotificationSettings()
        start(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")))
    }

    private fun start(intent: Intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            // No settings page to open: nothing to do.
        }
    }

    override fun vibrate() {
        val effect = VibrationEffect.createOneShot(VIBRATION_MILLIS, VibrationEffect.DEFAULT_AMPLITUDE)
        // The check is on Build directly, so that lint sees it.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java).defaultVibrator.vibrate(effect)
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java).vibrate(effect)
        }
    }
}
