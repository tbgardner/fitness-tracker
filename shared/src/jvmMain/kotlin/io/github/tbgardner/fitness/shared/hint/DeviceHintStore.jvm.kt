package io.github.tbgardner.fitness.shared.hint

/** No app runs on the JVM target: the hints stay in memory and are never written anywhere. */
actual class DeviceHintStore : HintStore by InMemoryHintStore()
