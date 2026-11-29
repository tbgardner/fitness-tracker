package io.github.tbgardner.fitness.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class PlatformIosTest {
    @Test
    fun runsOnIos() {
        assertEquals(Platform.IOS, platform)
    }
}
