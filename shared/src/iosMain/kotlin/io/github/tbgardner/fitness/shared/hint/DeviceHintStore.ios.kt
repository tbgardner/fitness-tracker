@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.tbgardner.fitness.shared.hint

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

/** A file in Application Support, protected until the first unlock after a start and left out of backups, as the drafts are. */
actual class DeviceHintStore internal constructor(private val store: HintStore) : HintStore by store {
    constructor() : this(DocumentHintStore(IosHintFile()))
}

private class IosHintFile : HintDocument {
    private val manager = NSFileManager.defaultManager

    private fun folder(): NSURL = requireNotNull(manager.URLForDirectory(NSApplicationSupportDirectory, NSUserDomainMask, null, true, null))
        .URLByAppendingPathComponent("hints")!!

    private fun path(): String = folder().URLByAppendingPathComponent("hints.json")!!.path!!

    override fun read(): String? {
        val path = path()
        if (!manager.fileExistsAtPath(path)) return null
        return NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null) ?: error("Unreadable")
    }

    override fun write(text: String) {
        manager.createDirectoryAtURL(folder(), true, null, null)
        val data = requireNotNull((text as NSString).dataUsingEncoding(NSUTF8StringEncoding))
        val path = path()
        val attributes = mapOf<Any?, Any?>(NSFileProtectionKey to NSFileProtectionCompleteUntilFirstUserAuthentication)
        check(manager.createFileAtPath(path, data, attributes)) { "Write failed" }
        NSURL.fileURLWithPath(path).setResourceValue(NSNumber(bool = true), NSURLIsExcludedFromBackupKey, null)
    }
}
