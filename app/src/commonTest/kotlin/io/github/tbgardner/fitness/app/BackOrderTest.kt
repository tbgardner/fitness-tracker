package io.github.tbgardner.fitness.app

import io.github.tbgardner.fitness.app.ui.BackLevel
import io.github.tbgardner.fitness.app.ui.BackOrder
import kotlin.test.Test
import kotlin.test.assertEquals

/** The order of going back (ARCH-010 D-8): the first open thing closes, and with nothing open the workout is left. */
class BackOrderTest {
    @Test
    fun `with nothing open going back leaves the workout`() {
        val calls = mutableListOf<String>()
        BackOrder().goBack { calls += "leave" }
        assertEquals(listOf("leave"), calls)
    }

    @Test
    fun `the menu closes first whatever the order things opened in`() {
        val order = BackOrder()
        val calls = mutableListOf<String>()
        order.register(BackLevel.Picker) { calls += "picker" }
        order.register(BackLevel.Question) { calls += "question" }
        order.register(BackLevel.ExerciseScreen) { calls += "exercise screen" }
        order.register(BackLevel.Menu) { calls += "menu" }
        order.register(BackLevel.Bins) { calls += "bins" }
        order.goBack { calls += "leave" }
        assertEquals(listOf("menu"), calls)
    }

    @Test
    fun `an unregistered thing is skipped and the next one closes`() {
        val order = BackOrder()
        val calls = mutableListOf<String>()
        order.register(BackLevel.Picker) { calls += "picker" }
        val unregisterQuestion = order.register(BackLevel.Question) { calls += "question" }
        order.goBack { calls += "leave" }
        unregisterQuestion()
        order.goBack { calls += "leave" }
        assertEquals(listOf("question", "picker"), calls)
    }

    @Test
    fun `all five levels close in the order menu then question then bins then exercise screen then picker then the workout`() {
        val order = BackOrder()
        val calls = mutableListOf<String>()
        val unregister = BackLevel.entries.reversed().associateWith { level ->
            order.register(level) { calls += level.name }
        }
        BackLevel.entries.forEach { level ->
            order.goBack { calls += "Workout" }
            unregister.getValue(level)()
        }
        order.goBack { calls += "Workout" }
        assertEquals(listOf("Menu", "Question", "Bins", "ExerciseScreen", "Picker", "Workout"), calls)
    }

    @Test
    fun `of two things at one level the one opened last closes first`() {
        val order = BackOrder()
        val calls = mutableListOf<String>()
        order.register(BackLevel.Question) { calls += "first" }
        order.register(BackLevel.Question) { calls += "second" }
        order.goBack { calls += "leave" }
        assertEquals(listOf("second"), calls)
    }
}
