# TST-002 TC-8.3.1 the PM signs off one logo

Manual case (`manual_reason: human_judgement`). Verifies SPEC-002/US-8.AC-3. No executable test exists or is needed.
Held by PLAN-002/TASK-28 (human task, runbook `sdlc/artifacts/visual-refresh/runbooks/TASK-28.md`).

## Given
Several logo options on the design canvas (board "Wordmark options" of UXD-002).

## When
The PM reviews them.

## Then
The PM signs off one logo.

## Evidence to attach
- The board "Wordmark options" on the canvas "Liftbook UX design (UXD-002)". UXD-002 Q-2 chose option 1, "Badge and name".
- Screenshots of the wordmark in the built app on Log in, Sign up, Verify your email, Password reset and the web rail
  (the places UXD-002 §3 names).

## Steps
1. Open the board and the chosen option.
2. Open each screen in the list above in the app and compare the wordmark with the chosen option.
3. Write any finding (fixed, or logged as a fast-lane change or issue).

## Record
| Screen | Wordmark matches the chosen option | Finding |
|---|---|---|
| Log in | yes | none |
| Sign up | yes | none |
| Verify your email | yes | none |
| Password reset | yes | none |
| Web rail | yes | none |

Logo chosen: option 1, "Badge and name" (UXD-002 Q-2)

## Result
Where the PM records it: this file (Outputs table of `runbooks/TASK-28.md`: "Logo sign-off").

- Result (signed off / not signed off): signed off
- PM name: Tiberiu Gradinariu
- Date: 2026-12-18 (confirmed with `sdlc/run confirm TASK-28`, sdlc/reviews/PLAN-002/TASK-28/human.yaml, PR #490)
