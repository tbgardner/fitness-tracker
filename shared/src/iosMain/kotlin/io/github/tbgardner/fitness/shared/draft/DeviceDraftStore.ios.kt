@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.tbgardner.fitness.shared.draft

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

/**
 * One file per user in Application Support (D-5), protected until the first unlock after a start and left out of backups.
 */
actual class DeviceDraftStore internal constructor(private val store: DraftStore) : DraftStore by store {
    constructor() : this(DocumentDraftStore(IosFileDocuments()))
}

private class IosFileDocuments : DraftDocuments {
    private val manager = NSFileManager.defaultManager

    private fun folder(): NSURL = requireNotNull(manager.URLForDirectory(NSApplicationSupportDirectory, NSUserDomainMask, null, true, null))
        .URLByAppendingPathComponent("drafts")!!

    private fun path(userId: String): String = folder().URLByAppendingPathComponent(draftFileName(userId))!!.path!!

    override fun read(userId: String): String? {
        val path = path(userId)
        if (!manager.fileExistsAtPath(path)) return null
        return NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null) ?: error("Unreadable")
    }

    override fun write(userId: String, text: String) {
        val folder = folder()
        manager.createDirectoryAtURL(folder, true, null, null)
        val data = requireNotNull((text as NSString).dataUsingEncoding(NSUTF8StringEncoding))
        val path = path(userId)
        val attributes = mapOf<Any?, Any?>(NSFileProtectionKey to NSFileProtectionCompleteUntilFirstUserAuthentication)
        check(manager.createFileAtPath(path, data, attributes)) { "Write failed" }
        NSURL.fileURLWithPath(path).setResourceValue(NSNumber(bool = true), NSURLIsExcludedFromBackupKey, null)
    }

    override fun delete(userId: String) {
        val path = path(userId)
        if (manager.fileExistsAtPath(path)) manager.removeItemAtPath(path, null)
    }
}
