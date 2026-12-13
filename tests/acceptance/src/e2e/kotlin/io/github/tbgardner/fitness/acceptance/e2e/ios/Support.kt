@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.tbgardner.fitness.acceptance.e2e.ios

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper
import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import io.github.tbgardner.fitness.acceptance.helper.CodeKind
import io.github.tbgardner.fitness.acceptance.helper.StoredCode
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.delay
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.writeToFile
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.fail

/** A test user (TST-001 test_data): the case's email made unique per run by a tag, removed after the test. Codes are never printed. */
class TestAccount(base: String, val password: String, private val helper: AcceptanceHelper = AcceptanceHelper()) {
    val email: String = base.substringBefore('@') + "+" + Random.nextLong(Long.MAX_VALUE).toString(36) + "@" + base.substringAfter('@')

    suspend fun newestCode(): StoredCode? = helper.newestCode(email, CodeKind.VERIFY)

    /** Asserts the account's status in the dev user pool (AdminGetUser, through the helper). */
    suspend fun assertStatus(expected: AccountStatus, message: String) {
        assertEquals(expected, helper.accountStatus(email), message)
    }

    /** The newest stored code once it differs from [after] (null: any code), polling the dev code catcher. */
    suspend fun awaitNewestCode(after: StoredCode?): StoredCode {
        repeat(60) {
            val code = newestCode()
            if (code != null && code != after) return code
            delay(1_000)
        }
        fail("no new code was stored for the account")
    }

    suspend fun remove() {
        helper.deleteUser(email)
    }
}

/** Runs [block] with a test account and removes the account afterwards. */
suspend fun withAccount(base: String, password: String, block: suspend (TestAccount) -> Unit) {
    val account = TestAccount(base, password)
    try {
        block(account)
    } finally {
        account.remove()
    }
}

/**
 * The folder of the evidence: the environment variable ACCEPTANCE_EVIDENCE_DIR, which the Gradle test task sets to a folder the
 * workflows upload (FLC-025); build/evidence in the simulator's working folder when it is not set.
 */
private fun evidenceRoot(): String = NSProcessInfo.processInfo.environment["ACCEPTANCE_EVIDENCE_DIR"] as? String ?: "build/evidence"

/**
 * Runs an iOS e2e case. When it fails, saves the screen it ended on and its semantics tree (as text, and in the test's output)
 * under the case's ID, then rethrows the failure unchanged (FLC-025). A failure to save is never the case's failure.
 */
@OptIn(ExperimentalTestApi::class)
internal fun runIosCase(caseId: String, body: suspend ComposeUiTest.() -> Unit) {
    Diagnostics.runOnce() // FLC-027: once per run, before the first case
    runIosCaseBody(caseId, body)
}

@OptIn(ExperimentalTestApi::class)
private fun runIosCaseBody(caseId: String, body: suspend ComposeUiTest.() -> Unit) = runComposeUiTest {
    try {
        body()
    } catch (e: Throwable) {
        saveFailureEvidence(this, caseId)
        throw e
    }
}

@OptIn(ExperimentalTestApi::class)
private fun saveFailureEvidence(test: ComposeUiTest, caseId: String) {
    try {
        saveScreenshot(test.onRoot().captureToImage(), caseId, "failure")
    } catch (e: Exception) {
        println("$caseId: no failure screenshot: ${e.message}")
    }
    for ((name, unmerged) in listOf("failure-semantics" to false, "failure-semantics-unmerged" to true)) {
        try {
            val tree = test.onRoot(useUnmergedTree = unmerged).printToString(maxDepth = Int.MAX_VALUE)
            println("$caseId $name:\n$tree")
            saveText(tree, caseId, "$name.txt")
        } catch (e: Exception) {
            println("$caseId: no $name: ${e.message}")
        }
    }
}

private fun saveText(text: String, caseId: String, fileName: String) {
    val folder = "${evidenceRoot()}/$caseId"
    NSFileManager.defaultManager.createDirectoryAtPath(folder, withIntermediateDirectories = true, attributes = null, error = null)
    @Suppress("CAST_NEVER_SUCCEEDS")
    (text as NSString).writeToFile("$folder/$fileName", atomically = true, encoding = NSUTF8StringEncoding, error = null)
}

internal fun saveScreenshot(image: ImageBitmap, caseId: String, name: String) {
    val folder = "${evidenceRoot()}/$caseId"
    NSFileManager.defaultManager.createDirectoryAtPath(folder, withIntermediateDirectories = true, attributes = null, error = null)
    val png = Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)?.bytes ?: return
    png.usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = png.size.toULong()).writeToFile("$folder/$name.png", atomically = true)
    }
}
