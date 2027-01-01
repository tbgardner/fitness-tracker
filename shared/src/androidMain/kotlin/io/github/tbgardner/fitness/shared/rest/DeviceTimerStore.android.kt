package io.github.tbgardner.fitness.shared.rest

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException

/** One file per user, and one for the device flag, in the app's no-backup folder: app-private, and left out of backups. */
actual class DeviceTimerStore internal constructor(private val store: TimerStore) : TimerStore by store {
    constructor(context: Context) : this(
        DocumentTimerStore(TimerFiles(File(context.applicationContext.noBackupFilesDir, "timer"))),
    )
}

internal class TimerFiles(private val folder: File) : TimerDocuments {
    private fun file(name: String) = File(folder, timerFileName(name))

    override fun read(name: String): String? {
        // AtomicFile restores a write that was cut off, so it is asked even when the base file is missing.
        return try {
            AtomicFile(file(name)).readFully().decodeToString()
        } catch (e: FileNotFoundException) {
            null
        }
    }

    override fun write(name: String, text: String) {
        folder.mkdirs()
        val file = AtomicFile(file(name))
        val stream = file.startWrite()
        try {
            stream.write(text.encodeToByteArray())
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
    }

    override fun delete(name: String) {
        AtomicFile(file(name)).delete()
    }
}
