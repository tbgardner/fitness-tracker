# TST-003 TC-3.1.1 a message from an outside mailbox to the contact address reaches the PM

Manual case (`manual_reason: physical_device_or_service`). Verifies CP-003/US-3.AC-1. No executable test exists or is needed.
Held by PLAN-003/TASK-25 (human task).

## Given
The contact address, and a mailbox outside fiare.app that is not the PM's.

## When
That mailbox sends an email to the contact address with the subject "Contact test 2026-12-21".

## Then
The email arrives in the PM's mailbox with that subject.

## Evidence to attach
- A screenshot of the received email in the PM's mailbox, showing the subject "Contact test 2026-12-21" and the time it arrived.
- The message headers of the received email (without the PM's address).
No real personal address or data in the evidence: hide the PM's own mailbox address and any user's address in screenshots
and headers (show only the domain), and never paste a password, code or token.

## Steps
1. From the outside mailbox, send an email to the contact address with the subject "Contact test 2026-12-21" and a short text without personal data.
2. Wait for it in the PM's mailbox (also look in the spam folder).
3. Check that the subject is exactly "Contact test 2026-12-21".
4. Take the screenshot and save the headers.

## Record
Evidence, both from Tiberiu's mailbox:
- The received email: [evidence/TC-3.1.1-received-2026-12-24.png](evidence/TC-3.1.1-received-2026-12-24.png).
- Gmail's summary of its headers: [evidence/TC-3.1.1-headers-2026-12-24.png](evidence/TC-3.1.1-headers-2026-12-24.png). SPF, DKIM and DMARC pass. It does not show the Reply-To header; Tiberiu read it separately and it holds the original sender's address.

The first forward failed. The parameter `/fiare/prod/contact-forward-to` had been created in us-east-1 instead of eu-central-1, so all three tries ended with `ParameterNotFoundException` and the `fitness-prod-mail-forwarder-errors` alarm fired. The parameter was then created in eu-central-1 and the stored message was forwarded again, as `infra/README.md` describes. No code changed. The time below includes that repair, so it is not the normal delivery time.

| Check | Result |
|---|---|
| Email arrived in the PM's mailbox | yes, on 2026-12-24 at 06:27 (UTC+2), in the inbox |
| Subject is "Contact test 2026-12-21" | yes |
| Minutes from sending to arrival | about 26, repair included: SES stored the message at 04:01:48 UTC and it was forwarded at 04:27:45 UTC |
| A reply goes to the original sender (TASK-25 runbook, step 2) | addressed correctly: Tiberiu's reply of 06:31 (UTC+2) has the original sender in its To. Its arrival in that mailbox has not been seen yet; that part does not go through the forwarder |
| The sender shows as "<original sender> via Fiare" (ARCH-003 D-6) | no: From is plain contact@fiare.app. This is not part of this case; the fix is to be FLC-067 |

## Result
Where the PM records it: this file (Outputs table of the TASK-25 runbook: "Sign-off of TC-3.1.1").

- Result (confirmed / not confirmed): confirmed
- PM name: Tiberiu Gradinariu
- Date: 2026-12-24
