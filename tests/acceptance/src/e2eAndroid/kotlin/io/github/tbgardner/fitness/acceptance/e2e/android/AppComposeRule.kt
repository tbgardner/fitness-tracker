package io.github.tbgardner.fitness.acceptance.e2e.android

import android.os.Handler
import android.os.Looper
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The compose rule of every Android e2e test (FLC-023, FLC-024).
 *
 * FLC-023: the rule's default composition dispatcher is an UnconfinedTestDispatcher. When the app's code resumes from another
 * dispatcher (its sign-in does its SRP maths in withContext(Dispatchers.Default)), an unconfined dispatcher resumes the app's
 * composition on that worker thread, and Compose then applies changes to views off the main thread. A StandardTestDispatcher queues
 * the resumption instead, and the rule runs the queued tasks inside runOnUiThread, so the composition stays on the main thread.
 *
 * FLC-024: a queued task runs only when something runs the test scheduler, and virtual time (delay) moves only when something
 * advances it. In the app, coroutines run when their thread is free and delays last real time. So [AppCoroutines] also runs the
 * scheduler on the main thread's looper every [AppCoroutines.PUMP_MS] ms, advancing virtual time by the same amount: the app's
 * coroutines run as in the app, on the main thread, in real time. The rule's own advancing (waitUntil, waitForIdle) stays.
 *
 * The source of the choice: androidx.compose.ui:ui-test 1.10.3 (the version Compose Multiplatform 1.10.3 uses),
 * ComposeUiTest.android.kt, AndroidComposeUiTestEnvironment: `customTestDispatcher = effectContext[ContinuationInterceptor] as?
 * TestDispatcher`; the composition dispatcher is that one, or an UnconfinedTestDispatcher. Any other dispatcher in the
 * effectContext (Dispatchers.Main) is replaced by the recomposer's interceptor, so only a TestDispatcher can be given. Its
 * scheduler is the MainTestClock's (MainTestClockImpl(scheduler = compositionCoroutineDispatcher.scheduler)), so a pump on the same
 * scheduler is what the clock itself would do: waitUntil runs `mainClockImpl.runCurrent()` once and then
 * `advanceTimeByFrame()` per iteration.
 */
fun createAppComposeRule(): ComposeTestRule {
    val coroutines = AppCoroutines()
    return AppComposeRule(createEmptyComposeRule(coroutines.dispatcher + MainThreadCheck.handler), coroutines)
}

/** The test scheduler of the composition dispatcher, run on the main thread in real time while a case runs. */
class AppCoroutines {
    val scheduler = TestCoroutineScheduler()
    val dispatcher = StandardTestDispatcher(scheduler)

    private val main = Handler(Looper.getMainLooper())
    private val pump = object : Runnable {
        override fun run() {
            // Never let a failing task end the app's process: the rule reports the failures it knows (its exception handler).
            runCatching {
                scheduler.advanceTimeBy(PUMP_MS)
                scheduler.runCurrent()
            }
            main.postDelayed(this, PUMP_MS)
        }
    }

    fun start() {
        main.post(pump)
    }

    fun stop() {
        main.removeCallbacks(pump)
    }

    /**
     * Whether coroutines are still queued to run now. Null when this version of the test library does not tell (the check is
     * `TestCoroutineScheduler.isIdle`, internal to kotlinx-coroutines-test, read by reflection).
     */
    fun isIdle(): Boolean? = runCatching { IS_IDLE.invoke(scheduler) as Boolean }.getOrNull()

    /** True when coroutines stayed queued over two looks 100 ms apart, although the pump runs them every [PUMP_MS] ms. */
    fun stayedQueued(): Boolean {
        if (isIdle() != false) return false
        Thread.sleep(2 * PUMP_MS + 80)
        return isIdle() == false
    }

    companion object {
        const val PUMP_MS = 10L
        private val IS_IDLE by lazy {
            TestCoroutineScheduler::class.java.getMethod("isIdle\$kotlinx_coroutines_test")
        }
    }
}

/**
 * The rule with the pump around each case, and the queued-coroutine check (FLC-024): when a wait times out while the app's
 * coroutines are still queued, the case fails with its name and that cause, not as a timeout on the screen it waited for.
 */
private class AppComposeRule(private val inner: ComposeTestRule, private val coroutines: AppCoroutines) : ComposeTestRule by inner {
    private var caseName = "unknown"

    override fun apply(base: Statement, description: Description): Statement {
        caseName = description.methodName ?: description.displayName
        return inner.apply(
            object : Statement() {
                override fun evaluate() {
                    coroutines.start()
                    try {
                        base.evaluate()
                    } finally {
                        coroutines.stop()
                    }
                }
            },
            description,
        )
    }

    override fun waitUntil(timeoutMillis: Long, condition: () -> Boolean) = checked("the condition") {
        inner.waitUntil(timeoutMillis, condition)
    }

    override fun waitUntil(conditionDescription: String, timeoutMillis: Long, condition: () -> Boolean) =
        checked(conditionDescription) { inner.waitUntil(conditionDescription, timeoutMillis, condition) }

    private fun checked(what: String, wait: () -> Unit) {
        try {
            wait()
        } catch (e: ComposeTimeoutException) {
            if (coroutines.stayedQueued()) {
                throw AssertionError("$caseName: the app's coroutines are still queued after waiting for $what", e)
            }
            throw e
        }
    }
}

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
