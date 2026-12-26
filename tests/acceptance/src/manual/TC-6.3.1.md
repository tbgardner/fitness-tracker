# TST-004 TC-6.3.1 after deleting an Apple account, Fiare is gone from the user's Apple apps

Manual case (`manual_reason: physical_device_or_service`). Verifies CP-004/US-6.AC-3. No executable test exists or is needed.
Held by PLAN-004/TASK-39 (human task, runbook: PLAN-004 TASK-39).

## Given
A logged-in user with an Apple account (returning.apple@example.com, one logged workout) who typed DELETE.

## When
The deletion completes.

## Then
The user is logged out and can no longer log in to that account. Their account, workout and custom exercises are no
longer retrievable by anyone, and Fiare no longer appears in the apps the user has signed in to with Apple.

## Evidence to attach
- A screenshot of the Apple account settings (Sign-In & Security, then "Sign in with Apple") before the deletion, showing Fiare in the list.
- A screenshot of the same settings right after the deletion, before any new sign-in, with Fiare no longer in the list.
- A screenshot of the app after the deletion, showing the user logged out.
- A screenshot of the attempt to log in again to the deleted account (done last; the old workout and custom exercises are not there).
- Confirmation that the profile item and the `APPLETOKEN#` item of the account are gone from the dev table (a read-only look by the tech lead, without printing any token), made right after the deletion.
No real personal address or data in the evidence: hide the PM's own Apple ID, name and email in screenshots (show only the domain), and never paste a password, code or token.

## Steps
1. On the real phone, use the dev build with `testProviders` off, so the real Apple provider is used (as in `runbooks/TASK-39.md`). Sign in with Apple using a real Apple account, so Fiare appears in its Apple account settings. The address in the case text (returning.apple@example.com) is only an example of the form.
2. Log one workout. Take the "before" screenshot of the Apple account settings.
3. Delete the account in the app: type DELETE and confirm. Wait for the deletion to complete.
4. Check that the app logs the user out. Write down whether the note that you can remove Fiare in your Apple account settings was shown.
5. Right away, before any new sign-in, open the Apple account settings and take the "after" screenshot. Fiare must not be listed.
6. Right away too, ask the tech lead to confirm that the token item is gone from the dev table.
7. Last: try to log in again with Apple. A new sign-in makes a new account (the old account, workout and custom exercises must not come back), and Fiare is expected to appear in the Apple settings again. Delete that new account afterwards, and do not use it for steps 5 or 6.

## Record
| Check | Result |
|---|---|
| Fiare listed in the Apple account settings before | yes / no |
| User logged out when the deletion completed | yes / no |
| Note that Fiare can be removed in the Apple account settings was shown | yes / no |
| Fiare no longer listed in the Apple account settings right after the deletion | yes / no |
| Token item gone from the dev table | yes / no |
| Log in again to the old account does not work, and the workout is not back (checked last) | yes / no |
| New account made by that log in deleted again | yes / no |
| Evidence files | |

Findings:

## Result
Where the PM records it: this file (Outputs table of `runbooks/TASK-39.md`).

- Result (confirmed / not confirmed):
- PM name:
- Date:
