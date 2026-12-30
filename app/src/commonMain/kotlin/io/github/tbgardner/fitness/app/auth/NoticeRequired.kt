package io.github.tbgardner.fitness.app.auth

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.ErrorCode

private const val FORBIDDEN = 403

/** An answer 403 PRIVACY_NOTICE_REQUIRED (ARCH-004 D-4, ARCH-007 D-5). */
internal fun Throwable.isNoticeRequired(): Boolean =
    this is ApiException && status == FORBIDDEN && error?.code == ErrorCode.PRIVACY_NOTICE_REQUIRED

/**
 * Where a failed request of the signed-in screens is reported (ARCH-007 D-5): when it was answered 403 PRIVACY_NOTICE_REQUIRED,
 * the notice step takes the place of the signed-in screens. Any other failure is left to the screen that asked.
 */
internal val LocalNoticeRequired = staticCompositionLocalOf<(Throwable) -> Unit> { {} }

/** The report of the failed requests of the screen in view; call it with every failure of a request. */
@Composable
internal fun rememberNoticeReport(): (Throwable) -> Unit = LocalNoticeRequired.current
