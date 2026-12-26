package io.github.tbgardner.fitness.app

/** Whether the build setting `testProviders` (ARCH-004 §3.1, D-8) is on: only for exactly "true". */
internal fun testProvidersOn(value: String): Boolean = value == "true"

/**
 * True in a dev build made with `-Pfitness.testProviders=true` (app/build.gradle.kts): the provider buttons then use the stand-in's
 * provider names (ARCH-004 D-8). Always false in a prod build, which is given no such property. PLAN-004/TASK-19 and TASK-20 read it.
 */
internal val testProviders: Boolean = testProvidersOn(BuildConfigurationValues.TEST_PROVIDERS)
