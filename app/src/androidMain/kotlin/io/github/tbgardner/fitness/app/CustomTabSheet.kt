package io.github.tbgardner.fitness.app

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import io.github.tbgardner.fitness.shared.auth.ProviderSheet
import io.github.tbgardner.fitness.shared.auth.ProviderSheetResult
import kotlinx.coroutines.CompletableDeferred

/**
 * The Android provider sheet (PLAN-004/TASK-33, ARCH-004 D-7): opens the address in a Custom Tab, which shares the browser's cookies,
 * and gets `fiare://auth/callback` back through the intent filter of [MainActivity].
 *
 * The activity forwards three events: [onNewIntent] with the callback, [onPause] and [onResume]. An open sheet ends in one of three
 * ways: the callback arrives (Android calls `onNewIntent` before `onResume`), so the result is [ProviderSheetResult.Callback]; the
 * activity is in front again with no callback, so the user closed the tab ([ProviderSheetResult.Closed]); the tab can't be started,
 * so [ProviderSheetResult.CouldNotOpen]. A callback that comes with no open sheet (the process was ended meanwhile) is ignored.
 */
internal class CustomTabSheet(private val activity: Activity) : ProviderSheet {
    private var waiting: CompletableDeferred<ProviderSheetResult>? = null
    private var activityLeft = false

    override suspend fun open(address: String): ProviderSheetResult {
        val result = CompletableDeferred<ProviderSheetResult>()
        // A sheet that is still open cannot be answered any more: it counts as closed.
        waiting?.complete(ProviderSheetResult.Closed)
        waiting = result
        activityLeft = false
        try {
            CustomTabsIntent.Builder().build().launchUrl(activity, Uri.parse(address))
        } catch (e: ActivityNotFoundException) {
            // No browser can show it.
            waiting = null
            return ProviderSheetResult.CouldNotOpen
        } catch (e: SecurityException) {
            waiting = null
            return ProviderSheetResult.CouldNotOpen
        }
        try {
            return result.await()
        } finally {
            if (waiting === result) waiting = null
        }
    }

    /** The activity got a new intent: the callback of the sheet, when it is the callback address. */
    fun onNewIntent(intent: Intent) {
        val address = intent.data?.toString() ?: return
        if (intent.action != Intent.ACTION_VIEW || !address.startsWith(CALLBACK_PREFIX)) return
        waiting?.complete(ProviderSheetResult.Callback(address))
    }

    fun onPause() {
        if (waiting != null) activityLeft = true
    }

    /** In front again after the sheet was shown, and still no callback: the user closed the tab. */
    fun onResume() {
        if (waiting != null && activityLeft) waiting?.complete(ProviderSheetResult.Closed)
    }

    private companion object {
        const val CALLBACK_PREFIX = "fiare://auth/callback"
    }
}
