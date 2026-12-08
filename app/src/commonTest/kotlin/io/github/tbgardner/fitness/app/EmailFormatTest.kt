package io.github.tbgardner.fitness.app

import io.github.tbgardner.fitness.app.auth.hasEmailFormat
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EmailFormatTest {
    @Test
    fun addressesHaveTheFormOfAnEmail() {
        listOf("a@example.com", "restart.user+tag@mail.example.com", "zoë@exämple.com").forEach {
            assertTrue(hasEmailFormat(it), it)
        }
    }

    @Test
    fun otherTextsDoNot() {
        listOf(
            "",
            "user",
            "user@",
            "@example.com",
            "user@example",
            "user@.com",
            "user@example.",
            "user@example..com",
            "a b@example.com",
            "a@b@example.com",
        ).forEach { assertFalse(hasEmailFormat(it), it) }
    }
}
