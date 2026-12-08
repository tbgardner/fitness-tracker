package io.github.tbgardner.fitness.app.ui

/** The words of the controls, as DES-001 §3.2 "Screen labels" gives them: tests find the controls by them. */
object ScreenLabels {
    const val EMAIL = "Email"
    const val PASSWORD = "Password"
    const val CODE = "Code"
    const val NEW_PASSWORD = "New password"
    const val SEND_RESET_CODE = "Send reset code"
    const val CHANGE_PASSWORD = "Change password"
    const val CALENDAR = "Calendar"
    const val PRS = "PRs"
    const val PROFILE = "Profile"
    const val SIGN_UP = "Sign up"
    const val LOG_IN = "Log in"
    const val LOG_OUT = "Log out"
    const val FORGOT_PASSWORD = "Forgot password"
    const val VERIFY = "Verify"
    const val VERIFY_YOUR_EMAIL = "Verify your email"
    const val BACK = "Back"
    const val PRIVACY_NOTICE_CHECKBOX = "I accept the privacy notice"

    /**
     * The link to the published notice under the checkbox (FLC-009, PLAN-001/TASK-33 Q-TASK-33-4; standing answer SA-1, for
     * DES-001 §3.2's next version). It must not contain "privacy notice": every test level finds the checkbox by that text.
     */
    const val READ_THE_NOTICE = "Read the notice"
}
