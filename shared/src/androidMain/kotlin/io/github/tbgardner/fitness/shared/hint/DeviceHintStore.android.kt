package io.github.tbgardner.fitness.shared.hint

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException

/** One file in the app's no-backup folder: app-private, and left out of backups. */
actual class DeviceHintStore internal constructor(private val store: HintStore) : HintStore by store {
    constructor(context: Context) : this(
        DocumentHintStore(HintFile(File(context.applicationContext.noBackupFilesDir, "hints/hints.json"))),
    )
}

internal class HintFile(private val file: File) : HintDocument {
    override fun read(): String? = try {
        // AtomicFile restores a write that was cut off, so it is asked even when the base file is missing.
        AtomicFile(file).readFully().decodeToString()
    } catch (e: FileNotFoundException) {
        null
    }

    override fun write(text: String) {
        file.parentFile?.mkdirs()
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try {
            stream.write(text.encodeToByteArray())
            atomic.finishWrite(stream)
        } catch (e: Exception) {
            atomic.failWrite(stream)
            throw e
        }
    }
}
