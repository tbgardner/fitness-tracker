# TST-002 TC-7.2.1 the PM signs off one app icon

Manual case (`manual_reason: human_judgement`). Verifies SPEC-002/US-7.AC-2. No executable test exists or is needed.
Held by PLAN-002/TASK-28 (human task, runbook `sdlc/artifacts/visual-refresh/runbooks/TASK-28.md`).

## Given
Several icon options on the design canvas, drawn by agents (board "App icon options" of UXD-002), and the installed
internal-testing builds.

## When
The PM reviews them.

## Then
The PM signs off one icon on Android and on iOS.

## Evidence to attach
- The board "App icon options" on the canvas "Liftbook UX design (UXD-002)". UXD-002 Q-1 chose option A, "Plate on lime".
- A photo or screenshot of the home screen of an Android phone with the installed internal-testing build.
- A photo or screenshot of the home screen of an iPhone with the installed internal-testing build.
- A screenshot of the browser tab with the favicon and the title "Liftbook" (SPEC-002/US-9.AC-6: the favicon is this icon).

## Steps
1. Install the newest internal-testing build on an Android phone and an iPhone.
2. Look at the icon, and the name under it, on each home screen. It is the signed-off icon, not the framework's or the platform's.
3. Compare it with the chosen option on the board. Look at the browser favicon too.
4. Write any finding (fixed, or logged as a fast-lane change or issue).

## Record
| Check | Android | iOS | Web favicon |
|---|---|---|---|
| Icon is the chosen option, in direction A's look | yes | yes | yes |
| Not the framework's or platform's icon | yes | yes | yes |

Icon chosen: option A, "Plate on lime" (UXD-002 Q-1)
Findings: none

## Result
Where the PM records it: this file (Outputs table of `runbooks/TASK-28.md`: "Icon sign-off").

- Result (signed off / not signed off), per platform: Android: signed off / iOS: signed off (web favicon: signed off)
- PM name: Tiberiu Gradinariu
- Date: 2026-12-18 (confirmed with `sdlc/run confirm TASK-28`, sdlc/reviews/PLAN-002/TASK-28/human.yaml, PR #490)
