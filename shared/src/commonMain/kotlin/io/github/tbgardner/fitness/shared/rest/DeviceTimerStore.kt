package io.github.tbgardner.fitness.shared.rest

/**
 * The platform's timer store (ARCH-006 §3.1), beside the drafts and in the same kind of place (ARCH-005 D-5). Android: files in
 * the app's no-backup folder (takes a `Context`). iOS: files in Application Support, protected until first unlock and left out of
 * backups. Web: `localStorage` under `fiare.timer.<user id>` and `fiare.timer.device`. The JVM target keeps it in memory.
 */
expect class DeviceTimerStore : TimerStore
