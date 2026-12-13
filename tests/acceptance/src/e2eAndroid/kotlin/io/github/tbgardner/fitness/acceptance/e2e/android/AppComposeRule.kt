package io.github.tbgardner.fitness.acceptance.e2e.android

import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.test.StandardTestDispatcher
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The compose rule of every Android e2e test (FLC-023).
 *
 * The rule's default composition dispatcher is an UnconfinedTestDispatcher. When the app's code resumes from another dispatcher
 * (its sign-in does its SRP maths in withContext(Dispatchers.Default)), an unconfined dispatcher resumes the app's composition on
 * that worker thread, and Compose then applies changes to views off the main thread (CalledFromWrongThreadException; two
 * threads composing at once; lost updates).
 *
 * The source: the `effectContext` parameter of createEmptyComposeRule, documented in androidx.compose.ui:ui-test
 * (ComposeUiTest.android.kt, AndroidComposeUiTestEnvironment): "If this context contains a TestDispatcher ..., it will be used for
 * composition and the MainTestClock". With a StandardTestDispatcher, a resumption is queued on the test scheduler, and the rule
 * runs the queued tasks only inside runOnUiThread (MainTestClockImpl.runCurrent / advanceTimeBy, ComposeIdlingResource.isIdleNow,
 * waitUntil; the standard-dispatcher support is on by default, ComposeUiTestFlags). So the composition runs on the main thread,
 * whichever thread resumes it. Checked against ui-test 1.10.x, the version Compose Multiplatform 1.10.3 uses.
 */
fun createAppComposeRule(): ComposeTestRule = createEmptyComposeRule(StandardTestDispatcher() + MainThreadCheck.handler)

/**
 * The thread check (FLC-023): a case fails, named, when Compose touched the app's views off the main thread. The handler records
 * the failure and rethrows it, so the rule still fails the case; [AndroidApp.close] then fails with the case's name.
 */
object MainThreadCheck {
    private val wrongThread = CopyOnWriteArrayList<Throwable>()

    val handler = CoroutineExceptionHandler { _, throwable ->
        if (generateSequence(throwable) { it.cause }.any { it.isWrongThread() }) wrongThread.add(throwable)
        throw throwable
    }

    fun reset() = wrongThread.clear()

    /** The recorded failure, if Compose applied a change off the main thread since [reset]. */
    fun failure(): Throwable? = wrongThread.firstOrNull()

    private fun Throwable.isWrongThread() = javaClass.name == WRONG_THREAD

    private const val WRONG_THREAD = "android.view.ViewRootImpl\$CalledFromWrongThreadException"
}
