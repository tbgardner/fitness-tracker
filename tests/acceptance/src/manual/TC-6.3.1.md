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
| Fiare listed in the Apple account settings before | yes (11:27) |
| User logged out when the deletion completed | yes |
| Note that Fiare can be removed in the Apple account settings was shown | no (Fiare had removed its own access) |
| Fiare no longer listed in the Apple account settings right after the deletion | yes (deletion 11:34:22, screenshot 11:34) |
| Token item gone from the dev table | yes, and the account is gone from the pool (read at 11:37) |
| Log in again to the old account does not work, and the workout is not back (checked last) | yes, a new sign-in starts a new account |
| New account made by that log in deleted again | yes |
| Evidence files | [before](evidence/TC-6.3.1-apple-list-before-2026-12-27.png), [after](evidence/TC-6.3.1-apple-list-after-2026-12-27.png) |

Times are Bucharest time, 2026-12-27. In the screenshots only the first letter of the other apps' names is left; the list is in
alphabetical order, so Fiare would stand between "e" and "G". The logged-out screen and the new sign-in were seen by the PM; no
screenshots of them are attached.

Findings: none. A first "after" screenshot (11:28) was not used, because Fiare had been removed by hand in the settings before it.

## Result
Where the PM records it: this file (Outputs table of `runbooks/TASK-39.md`).

- Result (confirmed / not confirmed): confirmed
- PM name: Tiberiu Gradinariu
- Date: 2026-12-27
