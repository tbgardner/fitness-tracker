package io.github.tbgardner.fitness.acceptance.e2e.support

import io.github.tbgardner.fitness.acceptance.e2e.WorkoutTexts

/*
 * How the browser e2e tests of PLAN-006/TASK-18 (TC-3.6.2, TC-5.5.1) start a rest and read it. The words are those of ARCH-006 §3.2
 * (Screen texts): the group "Rest, time left" whose value is "<m:ss>", and "Rest over".
 */
object RestTexts {
    const val TIME_LEFT = "Rest, time left"
    const val REST_OVER = "Rest over"
}

/**
 * Signs in to the fixed account [email] with the rest timer on and, when [restSeconds] is given, Back Squat's own rest time of that
 * many seconds (a rest of 0:15 or 1:00 is set through the API, TST-006 strategy). The account is made ready once, before the log-in.
 */
suspend fun Visitor.logInWithRestTimerOn(accounts: Accounts, email: String, password: String, restSeconds: Int? = null) {
    accounts.prepareFixed(email, password)
    if (restSeconds != null) accounts.helper.setRestTime(email, password, "back-squat", restSeconds)
    accounts.helper.setRestTimer(email, password, true)
    seeLoginScreen()
    logIn(email, password)
    seeSignedIn()
}

/**
 * Enters a new workout with [exercise], set 1 of [reps] × [weight], and leaves the weight field: the set is finished and the rest
 * starts. Returns the time (epoch ms) at which the visitor left the field.
 */
fun Visitor.startRest(exercise: String, reps: Int, weight: String): Long {
    startNewWorkout()
    openExerciseSearch()
    fill(WorkoutTexts.SEARCH_EXERCISES, exercise)
    choose(exercise)
    nextSet(exercise, 1)
    fill(WorkoutTexts.reps(exercise, 1), reps.toString())
    fill(WorkoutTexts.weight(exercise, 1), weight)
    val left = System.currentTimeMillis()
    nextSet(exercise, 2) // Tab leaves the weight field; the next set row appears
    return left
}

/** The time left in seconds that the group "Rest, time left" shows (waits until it shows one). */
fun Visitor.restTimeLeftSeconds(): Int {
    var seconds: Int? = null
    waitUntil("the group \"${RestTexts.TIME_LEFT}\" shows a time left") {
        seconds = readRestValue()
        seconds != null
    }
    return checkNotNull(seconds)
}

private fun Visitor.readRestValue(): Int? {
    val texts = page.getByLabel(RestTexts.TIME_LEFT, com.microsoft.playwright.Page.GetByLabelOptions().setExact(true))
        .evaluateAll(
            """els => els.flatMap(e => [e.getAttribute('aria-valuetext'), e.getAttribute('aria-valuenow'), e.innerText, e.textContent,
                 ...Array.from(e.querySelectorAll('*')).flatMap(c => [c.getAttribute('aria-label'), c.innerText])])""",
        ) as List<*>
    val clock = Regex("""\b(\d+):(\d{2})\b""")
    return texts.filterIsInstance<String>().firstNotNullOfOrNull { clock.find(it) }
        ?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }
}

/** Sleeps until [millis] (epoch ms); returns at once when it has come. */
fun sleepUntil(millis: Long) {
    val wait = millis - System.currentTimeMillis()
    if (wait > 0) Thread.sleep(wait)
}

/** "Rest over" is shown within [millis] ms (the case's tolerance for the run), not after the default wait of 30 s. */
fun Visitor.seeRestOverWithin(millis: Long) {
    page.getByText(RestTexts.REST_OVER).first().waitFor(com.microsoft.playwright.Locator.WaitForOptions().setTimeout(millis.toDouble()))
}
