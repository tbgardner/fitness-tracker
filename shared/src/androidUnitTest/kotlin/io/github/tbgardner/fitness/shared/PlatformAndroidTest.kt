package io.github.tbgardner.fitness.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class PlatformAndroidTest {
    @Test
    fun runsOnAndroid() {
        assertEquals(Platform.ANDROID, platform)
    }
}
