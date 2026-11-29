package io.github.tbgardner.fitness.shared

import kotlin.test.Test
import kotlin.test.assertEquals

class PlatformWasmJsTest {
    @Test
    fun runsOnWasmJs() {
        assertEquals(Platform.WASM_JS, platform)
    }
}
