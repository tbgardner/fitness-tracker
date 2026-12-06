package io.github.tbgardner.fitness.acceptance.e2e.support

import com.google.gson.JsonObject
import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import io.github.tbgardner.fitness.acceptance.e2e.WorkoutTexts
import java.time.LocalDate
import kotlin.test.assertEquals

/*
 * How the browser e2e tests find things on the calendar, the PR dashboard and the edit screen. DES-001 §3.2 gives the screen names,
 * the day cell and the dot labels (WorkoutTexts, Texts); "Delete workout" is the Spec's. Everything else is a PROPOSAL
 * (PLAN-001/TASK-23 Q-TASK-23-1), in this one object. The ui level (HistoryScreens.kt) and the Android and iOS tests have their own
 * copies of the same words; one answer is applied to all of them.
 */
object HistoryTexts {
    const val PREVIOUS_MONTH = "Previous month"
    const val LEGS_DOT = "Legs dot"
    const val CHEST_DOT = "Chest dot"

    /** The date and time the workout screen's "Date and time" field takes: "yyyy-MM-dd HH:mm" (Q-TASK-21-1 proposal). */
    fun dateTime(isoDate: String, time: String) = "$isoDate $time"

    /** The PR row of a set: "<reps> × <weight>" with the weight in kg (as the previous-performance cell, TC-5.2.1). */
    fun setPattern(reps: Int, weightKg: Int) = Regex("""\b$reps\s*×\s*$weightKg(\.0+)?\b""")
}

/**
 * The time zone the device of the case has: "UTC+2" is the zone "Etc/GMT-2" (the sign of the Etc zones is reversed). NFR-10 runs
 * TC-8.1.3 with UTC+2 and UTC−5 ("Etc/GMT+5"): the run sets the system property acceptance.timeZone for the second run.
 */
val deviceTimeZone: String = System.getProperty("acceptance.timeZone") ?: "Etc/GMT-2"

/** Gives the browser the device time zone [zoneId] (Chromium's emulation) and reloads the app, so that it starts in that zone. */
fun Visitor.useTimeZone(zoneId: String) {
    val session = page.context().newCDPSession(page)
    session.send("Emulation.setTimezoneOverride", JsonObject().apply { addProperty("timezoneId", zoneId) })
    page.reload()
}

/** Today's date on the browser's clock and in its time zone (yyyy-MM-dd). */
fun Visitor.today(): String = page.evaluate("new Date().toLocaleDateString('sv-SE')") as String

/**
 * Logs one workout with one exercise and one set, dated [dateTime] ("yyyy-MM-dd HH:mm") or now when null, and saves it.
 * The user is on the signed-in screen.
 */
fun Visitor.logWorkout(exercise: String, reps: Int, weightKg: String, dateTime: String?) {
    click(WorkoutTexts.LOG_WORKOUT)
    if (dateTime != null) fill(ExerciseTexts.DATE_TIME, dateTime)
    click(WorkoutTexts.ADD_EXERCISE)
    fill(WorkoutTexts.SEARCH_EXERCISES, exercise)
    page.getByText(exercise, Page.GetByTextOptions().setExact(true)).first().click()
    click(WorkoutTexts.addSet(exercise))
    fill(WorkoutTexts.reps(exercise, 1), reps.toString())
    fill(WorkoutTexts.weight(exercise, 1), weightKg)
    click(WorkoutTexts.SAVE_WORKOUT)
    see(Texts.CALENDAR)
}

/** Logs out and in again, so that what follows shows only what the API holds. */
fun Visitor.logOutAndIn(email: String, password: String) {
    click(Texts.LOG_OUT)
    seeLoginScreen()
    logIn(email, password)
    see(Texts.CALENDAR)
}

/** Shows the month of [isoDate] on the calendar, which opens on the current month, by choosing "Previous month". */
fun Visitor.showMonthOf(isoDate: String) {
    val target = LocalDate.parse(isoDate)
    val now = LocalDate.parse(today())
    val months = (now.year - target.year) * 12 + (now.monthValue - target.monthValue)
    repeat(months) { click(HistoryTexts.PREVIOUS_MONTH) }
}

/** The dots inside the cell of [isoDate]. */
fun Visitor.dotsInside(isoDate: String, dot: String): Locator =
    page.getByLabel(WorkoutTexts.dayCell(isoDate), Page.GetByLabelOptions().setExact(true))
        .getByLabel(dot, Locator.GetByLabelOptions().setExact(false))

fun Visitor.seeDotInside(isoDate: String, dot: String) = dotsInside(isoDate, dot).first().waitFor()

/** The cell of the day is shown and has no such dot. */
fun Visitor.seeNoDotInside(isoDate: String, dot: String) {
    page.getByLabel(WorkoutTexts.dayCell(isoDate), Page.GetByLabelOptions().setExact(true)).first().waitFor()
    assertEquals(0, dotsInside(isoDate, dot).count(), "$isoDate shows no \"$dot\"")
}
