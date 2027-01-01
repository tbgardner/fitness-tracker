package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.TextView
import java.util.concurrent.CopyOnWriteArrayList

/**
 * A screen of the test's own (FLC-231): a short text in the middle of an empty row, which keeps every touch the phone gives it. It
 * proves the swipe of [PhoneInput] by what arrives on a screen, with nothing of Fiare on it.
 */
class SwipeProbeActivity : Activity() {
    /** A touch as the screen got it: what it was, where, and when (ms since the phone was started). */
    data class Touch(val action: Int, val x: Float, val y: Float, val at: Long)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        touches.clear()
        val text = TextView(this).apply { text = TEXT }
        setContentView(
            FrameLayout(this).apply { addView(text, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.CENTER)) },
            FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT),
        )
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        touches += Touch(event.actionMasked, event.rawX, event.rawY, event.eventTime)
        return true
    }

    companion object {
        const val TEXT = "Own swipe probe"
        val touches = CopyOnWriteArrayList<Touch>()
    }
}
