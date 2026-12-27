package io.github.tbgardner.fitness.shared.draft

/**
 * The platform's draft store (D-5). Android: a file in the app's no-backup folder (takes a `Context`). iOS: a file in
 * Application Support, protected until first unlock and left out of backups. Web: `localStorage` under
 * `fiare.drafts.<user id>`. The JVM target keeps drafts in memory.
 */
expect class DeviceDraftStore : DraftStore
