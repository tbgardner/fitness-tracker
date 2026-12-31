# Accounts — UX

## Screens

<!-- from: UXD-004 §3 "Log in" -->
| Log in | US-2, US-3, US-4, US-7 | Wordmark; "Continue with Apple"; "Continue with Google"; "or" between two thin lines; "Email", "Password", "Log in"; "Forgot password", "Verify your email", "Sign up". 24 dp between the wordmark and the first button, 12 dp between everything else | Log in |

<!-- from: UXD-004 §3 "Sign up" -->
| Sign up | US-1, US-4, US-7 | Wordmark; "Create your account"; the two buttons; "or"; "Email", "Password" and its hint; the privacy-notice checkbox; "Read the notice"; "Sign up"; "Back". The checkbox belongs to the email form: the Apple and Google buttons work without it, because their users accept on the notice step | Sign up |

<!-- from: UXD-004 §3 "Log in and Sign up, wide (web)" -->
| Log in and Sign up, wide (web) | US-2, US-4 | The same column, at most 400 px wide and centred; no rail, as on every screen before login | Web log in |

<!-- from: UXD-004 §3 "Signing in" -->
| Signing in | US-1, US-2 | Wordmark; "Signing you in". Nothing to press | Signing in |

<!-- from: UXD-004 §3 "Notice step" -->
| Notice step | US-1, US-5, US-7 | Wordmark; "One more step"; the checkbox, not ticked; "Read the notice"; "Continue"; "Already have an account? Log in with your email" as a text button, which may wrap onto two lines on a narrow phone | Notice step |

<!-- from: UXD-004 §3 "Notice step, "Continue" pressed without the tick" -->
| Notice step, "Continue" pressed without the tick | US-5 | The checkbox and its label in the error colour with a 2 dp border; the existing message `sign_up_privacy_required` under it, as on the sign-up form | Notice step, not accepted |

<!-- from: UXD-004 §3 "Log in or Sign up after a cancelled sign-in" -->
| Log in or Sign up after a cancelled sign-in | US-4 | The cancelled message under the two buttons, above "or", as plain centred text: cancelling is no error | Log in, sign-in cancelled |

<!-- from: UXD-004 §3 "Log in or Sign up after a failed sign-in" -->
| Log in or Sign up after a failed sign-in | US-4 | The failed message in the same place, on the error card (border and icon in the error colour) | Log in, sign-in failed |

<!-- from: UXD-004 §3 "Sign up with an email that has an account" -->
| Sign up with an email that has an account | US-4 | The message, "Log in" and "Forgot password" above "Sign up", as today; the message also points to the Apple and Google buttons | Sign up, email already has an account |

<!-- from: UXD-004 §3 "Delete account" -->
| Delete account | US-6, US-7 | "Delete your account"; the existing warning; the account's email, as today; the field "Type DELETE to confirm"; "Confirm deletion", disabled; "Cancel" | Delete account |

<!-- from: UXD-004 §3 "Delete account, the word typed" -->
| Delete account, the word typed | US-6, US-7 | "Confirm deletion" is enabled once the field holds DELETE in any capitalisation | Delete account, word typed |

<!-- from: UXD-004 §3 "Log in after a deletion that Apple didn't accept" -->
| Log in after a deletion that Apple didn't accept | US-6 | The Apple note under the two buttons, where the cancelled message stands, as plain centred text. It is on this screen because the user is logged out by then | Log in, after deletion without Apple |

<!-- from: UXD-002 §3 "Verify your email (and the code entry after sign-up)" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Verify your email (and the code entry after sign-up) | US-1, US-8 | Wordmark; title; the existing message; "Code"; "Verify" | Verify your email |

<!-- from: UXD-002 §3 "Password reset" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Password reset | US-1, US-8 | Wordmark; title; "Email" and "Send reset code"; then "Code", "New password", "Change password" | Password reset |

<!-- from: UXD-002 §3 "Profile" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Profile | US-1, US-2 | "Log out" at the top; "Delete account" at the bottom, in the error colour | Profile |

## Navigation

<!-- from: UXD-004 §4 -->
- **To the provider and back:** a press on either button opens the provider's page over the app (on the web, in the same tab). Cancel and failure return to the screen the user started from, Log in or Sign up. Success shows Signing in, then the calendar, or the notice step for a new user.
- **Notice step:** "Continue" with the tick goes to the calendar. "Already have an account? Log in with your email" goes to Log in. The step has no "Back" and no navigation bar or rail; the phone's own back action leaves it for Log in without accepting, and the step comes back at the next sign-in ([CP-004/US-5.AC-4](../../artifacts/social-sign-in/CP-004.md#us-5-ac-4)).
- **Delete account:** as today. After the deletion the app shows Log in.

## States

<!-- from: UXD-004 §5 -->
- **Busy:** from the press on a provider button until its page has opened, every control of the screen is disabled at 40% opacity, so a second press does nothing. The same holds on the notice step while "Continue" or the login link runs, and on Delete account while the deletion runs.
- **Loading:** Signing in is a heading alone, announced to screen readers; no spinner.
- **Errors on the notice step and Delete account:** the existing network and unexpected-error messages, under the last control, in the error colour, as on Delete account today.
- **When a message goes away:** at the next press on a provider button or on the form's main button. Only one message about signing in is shown at a time. Messages of the email form stay where they are today.
- **Empty:** none of these screens shows data, so none has an empty state.
- **Words of the new messages** ([ARCH-004 §3.1 and §3.2](../../artifacts/social-sign-in/ARCH-004.md) say what each must say; the wording is [Q-1](../../artifacts/social-sign-in/UXD-004.md#q-1)):

| Resource | Text |
|---|---|
| `auth_error_provider_cancelled` | The sign-in was cancelled. |
| `auth_error_provider_failed` | The sign-in failed. Please try again, or use email and password. |
| `auth_error_account_exists` | An account with this email already exists. Log in, or continue with Apple or Google above. |
| `account_info_remove_apple_access` | Your account is deleted. You can remove Fiare in your Apple account settings, under Sign in with Apple. |

- **For the tests:** the failed message stands above the fields and holds the words "email" and "password", so a test that types after a failure finds the fields by their exact names.
