package io.github.tbgardner.fitness.acceptance.ui

import kotlin.test.Test
import kotlin.test.fail

// THROWAWAY (FLC-001 definition of done): never merge. Delete the branch once the check is done.
// What the ui job must show: probe_2 reported as FAILED, probe_1 and probe_3 still reported as passed, and the
// marker FLC001-PROBE-MARKER-7F3A in neither the job log nor the test-results-kotlin artifact.
class Flc001ProbeUiTest {
    @Test
    fun probe_1_passes_and_writes_the_marker() {
        println("FLC001-PROBE-MARKER-7F3A from a passing test")
    }

    @Test
    fun probe_2_fails_on_purpose_after_writing_the_marker() {
        println("FLC001-PROBE-MARKER-7F3A from a failing test")
        fail("FLC-001 probe: this case fails on purpose")
    }

    @Test
    fun probe_3_passes_after_the_failure() {
        println("FLC001-PROBE-MARKER-7F3A from the test after the failure")
    }
}
