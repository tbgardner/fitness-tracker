package io.github.tbgardner.fitness.app.ui

/**
 * Whether the phone says a screen reader runs, where the platform tells it apart (ARCH-010 D-5): true on iPhones while VoiceOver runs.
 * Android reports it as a longer time for messages ([androidx.compose.ui.platform.LocalAccessibilityManager]) instead, and the web
 * can't know, so both say false here.
 */
internal expect fun screenReaderRunning(): Boolean
