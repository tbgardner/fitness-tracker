package io.github.tbgardner.fitness.shared.rest

/** No app runs on the JVM target: the timer data stays in memory and is never written anywhere. */
actual class DeviceTimerStore : TimerStore by InMemoryTimerStore()
