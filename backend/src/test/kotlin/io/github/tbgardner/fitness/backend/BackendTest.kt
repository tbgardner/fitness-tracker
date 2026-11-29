package io.github.tbgardner.fitness.backend

import io.github.tbgardner.fitness.shared.Platform
import kotlin.test.Test
import kotlin.test.assertEquals

class BackendTest {
    @Test
    fun usesSharedModuleOnJvm() {
        assertEquals(Platform.JVM, sharedPlatform())
    }
}
