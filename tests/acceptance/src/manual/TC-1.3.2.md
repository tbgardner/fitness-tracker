# TST-004 TC-1.3.2 the calendar is shown in 30 seconds or less after signing up with Apple or Google

Manual case (`manual_reason: physical_device_or_service`). Verifies CP-004/US-1.AC-3 and CP-004/NFR-6. No executable test exists or is needed.
Held by PLAN-004/TASK-39 (human task, runbook: PLAN-004 TASK-39).

## Given
A phone already signed in to the provider, and a visitor with no Fiare account on the sign-up screen. The test is done
once with Apple and once with Google.

## When
They go from the sign-up screen, through the provider's page and the notice step, to the calendar, timed.

## Then
The calendar is shown in 30 seconds or less, for Apple and for Google.

| Example | Expected |
|---|---|
| Apple | calendar shown in ≤ 30 s |
| Google | calendar shown in ≤ 30 s |

## Evidence to attach
- For each provider, a screen recording of the whole run with a stopwatch or the phone's clock in view, from the moment the sign-up screen is shown to the calendar.
- The time read from it, in seconds, for each provider.
- A screenshot of the phone's settings that shows it is signed in to that provider (Apple account or Google account) before the run, with the account name and address hidden (show only the domain).
No real personal address or data in the evidence: hide the PM's own address and name in screenshots and recordings, and never paste a password, code or token.

## Steps
1. Use the dev build with `testProviders` off (the real providers, as in `runbooks/TASK-39.md`) on a real phone that is already signed in to the provider. Use a provider account that has no Fiare account in the dev pool yet (delete the old one first if it has one).
2. Open the app on the sign-up screen. Start the recording and the stopwatch with the sign-up screen shown, before any tap.
3. Tap "Continue with Apple". Go through the provider's page and the notice step ("One more step", "I accept the privacy notice", "Continue") to the calendar.
4. Stop the stopwatch when the calendar is shown. Write down the time.
5. Repeat the run with "Continue with Google", with a Google account that has no Fiare account.
6. If a time is over 30 seconds, write what took the time (network, the provider's page, the notice step) and do not mark the case as confirmed.

## Record
| Check | Apple | Google |
|---|---|---|
| Phone already signed in to the provider | yes | yes |
| Visitor had no Fiare account | yes | yes |
| Time from the sign-up screen to the calendar (s) | 26 | 15 |
| Calendar shown in ≤ 30 s | yes | yes |
| Evidence file | none, see Findings | none, see Findings |

iPhone 17 Pro Max, iOS 27.2.1, dev build of edc9365 with `testProviders` off.

Findings: the times are the PM's own, read during the run. No recording or settings screenshot is attached.

## Result
Where the PM records it: this file (Outputs table of `runbooks/TASK-39.md`).

- Result (confirmed / not confirmed), per provider: Apple: confirmed / Google: confirmed
- PM name: Tiberiu Gradinariu
- Date: 2026-12-27
