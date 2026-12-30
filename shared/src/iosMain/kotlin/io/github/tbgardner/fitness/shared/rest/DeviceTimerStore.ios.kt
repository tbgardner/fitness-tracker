@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.tbgardner.fitness.shared.rest

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileProtectionCompleteUntilFirstUserAuthentication
import platform.Foundation.NSFileProtectionKey
import platform.Foundation.NSNumber
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataUsingEncoding
import platform.Foundation.stringWithContentsOfFile

/** Files in Application Support, protected until the first unlock after a start and left out of backups, as the drafts are. */
actual class DeviceTimerStore internal constructor(private val store: TimerStore) : TimerStore by store {
    constructor() : this(DocumentTimerStore(IosTimerFiles()))
}

private class IosTimerFiles : TimerDocuments {
    private val manager = NSFileManager.defaultManager

    private fun folder(): NSURL = requireNotNull(manager.URLForDirectory(NSApplicationSupportDirectory, NSUserDomainMask, null, true, null))
        .URLByAppendingPathComponent("timer")!!

    private fun path(name: String): String = folder().URLByAppendingPathComponent(timerFileName(name))!!.path!!

    override fun read(name: String): String? {
        val path = path(name)
        if (!manager.fileExistsAtPath(path)) return null
        return NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null) ?: error("Unreadable")
    }

    override fun write(name: String, text: String) {
        val folder = folder()
        manager.createDirectoryAtURL(folder, true, null, null)
        val data = requireNotNull((text as NSString).dataUsingEncoding(NSUTF8StringEncoding))
        val path = path(name)
        val attributes = mapOf<Any?, Any?>(NSFileProtectionKey to NSFileProtectionCompleteUntilFirstUserAuthentication)
        check(manager.createFileAtPath(path, data, attributes)) { "Write failed" }
        NSURL.fileURLWithPath(path).setResourceValue(NSNumber(bool = true), NSURLIsExcludedFromBackupKey, null)
    }

    override fun delete(name: String) {
        val path = path(name)
        if (manager.fileExistsAtPath(path)) manager.removeItemAtPath(path, null)
    }
}
