@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.tbgardner.fitness.acceptance.e2e.ios

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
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

internal fun saveScreenshot(image: ImageBitmap, caseId: String, name: String) {
    val folder = "build/evidence/$caseId"
    NSFileManager.defaultManager.createDirectoryAtPath(folder, withIntermediateDirectories = true, attributes = null, error = null)
    val png = Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)?.bytes ?: return
    png.usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = png.size.toULong()).writeToFile("$folder/$name.png", atomically = true)
    }
}
