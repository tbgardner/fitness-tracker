package io.github.tbgardner.fitness.acceptance.e2e.support

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * The store screenshots that the Android and iOS e2e workflows copy into a pipeline output (DES-002 D-11, PLAN-002/TASK-29), and
 * the pipeline check that judges them. The layout is a proposal until TASK-29 builds the step (PLAN-002/TASK-11 Q-TASK-11-1):
 * `<output>/<store>/<screen>.png`, with the stores `android` (Google Play) and `ios` (App Store) and the screens named after
 * what they show. The output folder comes from the environment variable STORE_SCREENSHOTS_DIR.
 */
object StoreScreenshots {
    val STORES = listOf("android", "ios")
    val SCREENS = listOf("calendar", "log-workout", "prs")

    private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    /** The repository root: the closest parent of the working folder that holds `.github/scripts`. */
    val repoRoot: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .firstOrNull { File(it, ".github/scripts/check-visual-refresh.sh").isFile }
        ?: error("no .github/scripts/check-visual-refresh.sh above ${File("").absolutePath}")

    /** The pipeline output with the store screenshots. */
    fun output(): File {
        val path = System.getenv("STORE_SCREENSHOTS_DIR")
        check(!path.isNullOrBlank()) { "STORE_SCREENSHOTS_DIR is not set: the e2e workflows make no store screenshots output yet" }
        return File(path).also { check(it.isDirectory) { "the store screenshots output $path is not a folder" } }
    }

    /** The files of a store's folder, by name; empty when the store has no folder. */
    fun filesOf(store: String): List<String> =
        File(output(), store).listFiles()?.filter { it.isFile }?.map { it.name }?.sorted().orEmpty()

    fun isPng(file: File): Boolean = file.isFile && file.length() > PNG_SIGNATURE.size &&
        file.inputStream().use { input -> ByteArray(PNG_SIGNATURE.size).also { input.read(it) }.contentEquals(PNG_SIGNATURE) }

    class Result(val status: Int, val output: String)

    /** Runs `check-visual-refresh.sh screenshots <output>` (DES-002 D-11), the check of the sizes against the store rules. */
    fun runCheck(): Result {
        val process = ProcessBuilder("bash", File(repoRoot, ".github/scripts/check-visual-refresh.sh").path, "screenshots", output().path)
            .redirectErrorStream(true)
            .start()
        val text = process.inputStream.bufferedReader().readText()
        check(process.waitFor(60, TimeUnit.SECONDS)) { "the screenshots check did not finish" }
        return Result(process.exitValue(), text)
    }
}
