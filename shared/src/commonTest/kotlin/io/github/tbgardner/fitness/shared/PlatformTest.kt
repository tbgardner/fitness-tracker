package io.github.tbgardner.fitness.shared

import kotlin.test.Test
import kotlin.test.assertTrue

/** PLAN-001/TASK-1 definition of done: a sample test in `shared` runs on JVM, Android, iOS and wasmJs. */
class PlatformTest {
    @Test
    fun commonCodeRunsOnEveryTarget() {
        assertTrue(platform in Platform.entries)
    }
}
