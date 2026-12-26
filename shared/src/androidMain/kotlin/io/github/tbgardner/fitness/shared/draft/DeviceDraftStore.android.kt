package io.github.tbgardner.fitness.shared.draft

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException

/** One file per user in the app's no-backup folder (D-5): app-private, and left out of backups. */
actual class DeviceDraftStore internal constructor(private val store: DraftStore) : DraftStore by store {
    constructor(context: Context) : this(
        DocumentDraftStore(FileDocuments(File(context.applicationContext.noBackupFilesDir, "drafts"))),
    )
}

private class FileDocuments(private val folder: File) : DraftDocuments {
    private fun file(userId: String) = File(folder, draftFileName(userId))

    override fun read(userId: String): String? {
        // AtomicFile restores a write that was cut off, so it is asked even when the base file is missing.
        return try {
            AtomicFile(file(userId)).readFully().decodeToString()
        } catch (e: FileNotFoundException) {
            null
        }
    }

    override fun write(userId: String, text: String) {
        folder.mkdirs()
        val file = AtomicFile(file(userId))
        val stream = file.startWrite()
        try {
            stream.write(text.encodeToByteArray())
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
    }

    override fun delete(userId: String) {
        AtomicFile(file(userId)).delete()
    }
}
