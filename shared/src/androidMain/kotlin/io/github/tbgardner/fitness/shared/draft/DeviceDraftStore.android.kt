package io.github.tbgardner.fitness.shared.draft

import android.content.Context
import android.util.AtomicFile
import java.io.File

/** One file per user in the app's no-backup folder (D-5): app-private, and left out of backups. */
actual class DeviceDraftStore internal constructor(private val store: DraftStore) : DraftStore by store {
    constructor(context: Context) : this(
        DocumentDraftStore(FileDocuments(File(context.applicationContext.noBackupFilesDir, "drafts"))),
    )
}

private class FileDocuments(private val folder: File) : DraftDocuments {
    private fun file(userId: String) = File(folder, draftFileName(userId))

    override fun read(userId: String): String? {
        val file = file(userId)
        return if (file.exists()) AtomicFile(file).readFully().decodeToString() else null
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
