package io.github.tbgardner.fitness.backend.profile

import io.github.tbgardner.fitness.backend.api.ApiError
import io.github.tbgardner.fitness.backend.api.Caller

/**
 * The notice gate of the router (ARCH-004 D-4, AP-1; CP-004/BR-5, US-5.AC-4). It reads the caller's profile; when there is
 * none, it reads the account and answers 403 `PRIVACY_NOTICE_REQUIRED` only for an account that exists, is enabled and has no
 * privacy-notice version. In every other case (profile found, account deleted or disabled, version present) it lets the
 * operation run, which then behaves as before. It logs nothing.
 */
class NoticeGate(private val profiles: ProfileStore, private val accounts: AccountDirectory) {
    fun check(caller: Caller) {
        if (profiles.find(caller.userId) != null) return
        val account = accounts.find(caller.username) ?: return
        if (account.enabled && account.privacyNoticeVersion.isNullOrEmpty()) throw ApiError.privacyNoticeRequired()
    }
}
