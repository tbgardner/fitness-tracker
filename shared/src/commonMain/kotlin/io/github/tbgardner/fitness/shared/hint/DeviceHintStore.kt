package io.github.tbgardner.fitness.shared.hint

/**
 * The platform's hint store (ARCH-010 §3.1), beside the drafts and in the same kind of place (ARCH-005 D-5). Android: a file in
 * the app's no-backup folder (takes a `Context`). iOS: a file in Application Support, protected until first unlock and left out of
 * backups. Web: `localStorage` under `fiare.hints`. The JVM target keeps it in memory.
 */
expect class DeviceHintStore : HintStore
