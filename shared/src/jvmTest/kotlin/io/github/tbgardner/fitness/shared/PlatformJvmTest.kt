package io.github.tbgardner.fitness.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class PlatformJvmTest {
    @Test
    fun runsOnJvm() {
        assertEquals(Platform.JVM, platform)
    }
}
