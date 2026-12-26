package io.github.tbgardner.fitness.shared.draft

/** No app runs on the JVM target: the drafts stay in memory and are never written anywhere. */
actual class DeviceDraftStore : DraftStore by InMemoryDraftStore()
