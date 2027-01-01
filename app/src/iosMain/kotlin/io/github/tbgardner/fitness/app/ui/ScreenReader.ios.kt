package io.github.tbgardner.fitness.app.ui

import platform.UIKit.UIAccessibilityIsVoiceOverRunning

internal actual fun screenReaderRunning(): Boolean = UIAccessibilityIsVoiceOverRunning()
