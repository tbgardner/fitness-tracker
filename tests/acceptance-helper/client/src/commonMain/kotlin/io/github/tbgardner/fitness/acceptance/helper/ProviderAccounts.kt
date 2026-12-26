package io.github.tbgardner.fitness.acceptance.helper

/** The stand-in's two providers (ARCH-004 D-8): the page's name, Cognito's identity provider name and the first path segment. */
enum class StandInProvider(val label: String, val identityProvider: String, val path: String) {
    APPLE("Apple", "TestApple", "apple"),
    GOOGLE("Google", "TestGoogle", "google"),
}

/** The words of the stand-in's page (ARCH-004 §3.2 "Test provider page"). The e2e tests find its fields and buttons by these only. */
object TestProviderPageText {
    const val ACCOUNT_ID = "Account id"
    const val EMAIL = "Email"
    const val ACCESS_CODE = "Access code"
    const val EMAIL_IS_VERIFIED = "Email is verified"
    const val HIDE_MY_EMAIL = "Hide my email"
    const val SIGN_IN = "Sign in"
    const val CANCEL = "Cancel"
    const val FAIL = "Fail"

    fun heading(provider: StandInProvider) = "Test sign-in with ${provider.label}"
}

/** What a tester types on the stand-in's page for one account. The access code is not part of it: it is a secret, from the helper. */
data class ProviderSignInForm(val accountId: String, val email: String, val emailVerified: Boolean = true, val hideEmail: Boolean = false) {
    /** Never shows the email: CI logs are public (CP-004/NFR-2). */
    override fun toString(): String = "ProviderSignInForm(accountId=$accountId)"
}

/**
 * One provider account of the stand-in's (TST-004 test_data, ARCH-004 D-8), as the e2e levels use it. The ids and emails are made the
 * way the integration level makes them (`FixedProviderAccount`), so both levels meet the same accounts: the email is
 * `<case local>+fixed-<key>@example.com` and the account id is that local part with the `+` turned into a `.`. A new-user account
 * (their own job, `dev-destructive`) has the id `newuser-<key>` and the email `user+newuser-<key>@example.com`. Every email is on
 * example.com; the hidden Apple address is `<id>@privaterelay.example.com`.
 */
class ProviderAccount(
    val key: String,
    val provider: StandInProvider,
    private val caseEmail: String,
    private val emailVerified: Boolean = true,
    private val hideEmail: Boolean = false,
    val newUser: Boolean = false,
) {
    /** The email typed on the page. A fixed account has no run slot: one set is shared by every level and slot (Q-TASK-9-3). */
    fun email(): String = if (newUser) {
        "user+newuser-$key@example.com"
    } else {
        caseEmail.substringBefore('@') + "+fixed-$key@" + caseEmail.substringAfter('@')
    }

    fun accountId(): String = if (newUser) "newuser-$key" else email().substringBefore('@').replace('+', '.')

    /** The user name Cognito makes for it: `TestGoogle_<id>` or `TestApple_<id>` (ARCH-004 D-8). */
    val userName: String get() = "${provider.identityProvider}_${accountId()}"

    /** The email Cognito gets from the provider: the typed one, or for "Hide my email" the relay address. */
    fun shownEmail(): String = if (hideEmail) "${accountId()}@privaterelay.example.com" else email()

    fun form() = ProviderSignInForm(accountId(), email(), emailVerified, hideEmail)
}

/** The accounts of the stand-in (TST-004 test_data). The nine fixed accounts are ten ids: `both@example.com` has a Google and an Apple id. */
object ProviderAccounts {
    val returningGoogle = ProviderAccount("returning-google", StandInProvider.GOOGLE, "returning.google@example.com")
    val returningApple = ProviderAccount("returning-apple", StandInProvider.APPLE, "returning.apple@example.com")
    val hiddenApple = ProviderAccount("hidden-apple", StandInProvider.APPLE, "hidden.apple@example.com", hideEmail = true)
    val joinedGoogle = ProviderAccount("joined-google", StandInProvider.GOOGLE, "joined@example.com")
    val joinedApple = ProviderAccount("joined-apple", StandInProvider.APPLE, "joined.apple@example.com")
    val bothGoogle = ProviderAccount("both", StandInProvider.GOOGLE, "both@example.com")
    val bothApple = ProviderAccount("both", StandInProvider.APPLE, "both@example.com")
    val newProvider1 = ProviderAccount("new-provider1", StandInProvider.GOOGLE, "new.provider1@example.com")
    val newApple = ProviderAccount("new-apple", StandInProvider.APPLE, "new.apple@example.com")
    val unverified = ProviderAccount("unverified", StandInProvider.GOOGLE, "unverified@example.com", emailVerified = false)

    /** The fixed accounts, never deleted: ten ids, one unit each of the stand-in's guard. */
    val fixed: List<ProviderAccount> =
        listOf(
            returningGoogle, returningApple, hiddenApple, joinedGoogle, joinedApple, bothGoogle, bothApple, newProvider1, newApple,
            unverified,
        )

    /** The accounts of the notice step (ARCH-004 D-8, 7 and 8): the only ones the helper resets to "not accepted" (FLC-077). */
    val noticeStep: List<ProviderAccount> = listOf(newProvider1, newApple)

    /**
     * The only accounts whose workouts and custom exercises the helper removes (FLC-078, FLC-080): the notice step's, the returning ones
     * and the hidden Apple one.
     */
    val userDataReset: List<ProviderAccount> = noticeStep + listOf(returningGoogle, returningApple, hiddenApple)

    private fun newUser(key: String, provider: StandInProvider, hide: Boolean = false) =
        ProviderAccount(key, provider, "user@example.com", hideEmail = hide, newUser = true)

    /** The six account ids of the new-user cases, reused every run and run only by the `dev-destructive` job. */
    val newUsers: List<ProviderAccount> =
        listOf(
            newUser("victim", StandInProvider.GOOGLE),
            newUser("notice-delete", StandInProvider.GOOGLE),
            newUser("apple-delete", StandInProvider.APPLE),
            newUser("google-delete", StandInProvider.GOOGLE),
            newUser("apple-refused", StandInProvider.APPLE),
            newUser("hidden-delete", StandInProvider.APPLE, hide = true),
        )
}
