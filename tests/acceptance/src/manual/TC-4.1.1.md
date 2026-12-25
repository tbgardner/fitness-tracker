# TST-003 TC-4.1.1 account emails come from Fiare at no-reply@fiare.app

Manual case (`manual_reason: physical_device_or_service`). Verifies CP-003/US-4.AC-1. No executable test exists or is needed.
Held by PLAN-003/TASK-31 (human task).

## Given
A user on prod.

## When
They take each action of the examples (sign up; ask for a new code on the code entry shown after sign-up; ask for a new code in "Verify your email" for a pending account; ask for a password reset code) and the account email arrives.

## Then
Its sender is the name "Fiare" with the address no-reply@fiare.app, its subject names "Fiare" and does not contain "Fitness tracker", it carries a 6-digit code, and the rest of the email is as in CP-001.

## Evidence to attach
- One screenshot per action of the received email: sender name and address, subject, the body (hide the code if it is still valid).
No real personal address or data in the evidence: hide the PM's own mailbox address and any user's address in screenshots
and headers (show only the domain), and never paste a password, code or token.

## Steps
1. Use a mailbox the tester controls (example: a new mailbox, not the PM's own), on prod.
2. Take each action of the examples in turn; each uses one email (about 20 prod emails in all for the acceptance).
3. For each email check the sender name and address, the subject, the 6-digit code and the body against CP-001.
4. Take the screenshots.

## Record
Evidence, from Tiberiu's screenshots of 2026-12-25; codes and addresses are hidden in the copies kept here:
- The sign-up email, received at 07:23 (UTC+2): [evidence/TC-4.1.1-sign-up-email-2026-12-25.png](evidence/TC-4.1.1-sign-up-email-2026-12-25.png). The original shows 6 digits.
- The new code asked for on the code entry shown after sign-up, received at 07:38 (UTC+2): [evidence/TC-4.1.1-new-code-after-sign-up-2026-12-25.png](evidence/TC-4.1.1-new-code-after-sign-up-2026-12-25.png), whose original shows 6 digits, and Gmail's summary of its headers with the subject: [evidence/TC-4.1.1-new-code-after-sign-up-headers-2026-12-25.png](evidence/TC-4.1.1-new-code-after-sign-up-headers-2026-12-25.png).
- The new code in "Verify your email", received at 07:40 (UTC+2): [evidence/TC-4.1.1-new-code-verify-your-email-2026-12-25.png](evidence/TC-4.1.1-new-code-verify-your-email-2026-12-25.png). The original shows 6 digits. Tiberiu sent it in reply to the request for this step, without naming the step.
- The password reset code, received at 07:41 (UTC+2): [evidence/TC-4.1.1-password-reset-2026-12-25.png](evidence/TC-4.1.1-password-reset-2026-12-25.png). The original shows 6 digits.

The last two screenshots don't show the subject. Tiberiu read it and confirmed that all the code emails come from no-reply@fiare.app with the subject "Verify your new Fiare account".

| Action | Sender is "Fiare" <no-reply@fiare.app> | Subject names "Fiare", not "Fitness tracker" | 6-digit code | Rest as in CP-001 |
|---|---|---|---|---|
| Sign up | yes | yes, "Verify your new Fiare account" | yes | yes, the body is Cognito's standard text "The verification code to your new account is" and the code |
| New code on the code entry shown after sign-up | yes | yes, "Verify your new Fiare account" | yes | yes, same body as the sign-up email |
| New code in "Verify your email" for a pending account | yes | yes, "Verify your new Fiare account" | yes | yes, same body as the sign-up email |
| Password reset code | yes | yes, "Verify your new Fiare account" | yes | yes, same body as the sign-up email |

## Result
Where the PM records it: this file (Outputs table of the TASK-31 runbook: "Sign-off of TC-4.1.1").

- Result (confirmed / not confirmed): confirmed
- PM name: Tiberiu Gradinariu
- Date: 2026-12-25
