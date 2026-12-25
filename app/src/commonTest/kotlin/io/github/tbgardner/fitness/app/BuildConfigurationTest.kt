package io.github.tbgardner.fitness.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** FLC-075 (PLAN-004/TASK-14 Q-TASK-14-1): the provider sign-in values of the build configuration (ARCH-004 §3.1, D-7, D-8). */
class BuildConfigurationTest {
    @Test
    fun testProvidersAreOnOnlyForExactlyTrue() {
        assertTrue(testProvidersOn("true"))
        listOf("false", "", "TRUE", "1").forEach { value ->
            assertFalse(testProvidersOn(value), "testProvidersOn(\"$value\")")
        }
    }

    /** The test build is given none of the three properties, like a prod build before PLAN-004/TASK-14. */
    @Test
    fun aBuildWithoutTheSettingsHasNoTestProvidersAndEmptyAddresses() {
        assertEquals("false", BuildConfigurationValues.TEST_PROVIDERS)
        assertEquals("", BuildConfigurationValues.AUTH_DOMAIN)
        assertEquals("", BuildConfigurationValues.REDIRECT_URL)
    }
}
