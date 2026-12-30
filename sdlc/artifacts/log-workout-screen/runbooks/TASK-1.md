# PLAN-010/TASK-1 — runbook: try Apple's bar and the keyboard on the iPhone

Executor: human (Tiberiu, PM and tech lead), `when: setup`, before any agent starts. Claude prepares steps 1 to 3 in the project thread; steps 4 to 7 take about 15 minutes.
Definition of done (PLAN-010): the Outputs table is filled in and on this Brief's branch; the differences between ARCH-010 and `main` are settled; it is written down how Apple's bar shows its glass; the trial code is not merged.

## Before
BRF-006 and BRF-007 are on `main`.

## Steps
1. **Compare with `main` (Claude):** the workout screen, the draft, the rest row, the time between sets and the test helpers against ARCH-010 §2, §3.2 and §4 and against PLAN-010's tasks. A difference that changes a decision or a task becomes a new version of that document, which you approve before you go on.
2. **Settings of the run (Claude):** BRF-010 in `sdlc/run.yaml` as a hands-off Brief, with its own block of fast-lane numbers.
3. **Trial build (Claude):** the throwaway branch `trial/log-workout-bar`, made from `main`, with (a) Apple's bar on the workout screen: solid background, back, the menu and a lime save button; (b) the same bar without a background of its own and the colour drawn behind it, chosen by an entry of the menu; (c) the host view that no longer moves for the keyboard, and the keyboard bar with its three icons, of which "Close keyboard" at the right edge closes the keyboard and starts the rest.
4. **Install it** on the iPhone from Xcode, from the Mac's checkout of that branch.
5. **The bar:** open a workout with three exercises and scroll it. Are the buttons glass? Does the menu open as glass? Can you read a set through the bar? Hold back and save: does the name show? Then the same with version (b). Then turn on Settings > Accessibility > Display & Text Size > Reduce Transparency and look again.
6. **The keyboard:** scroll to the top, the middle and the end, and tap a field each time. Nothing may stand under the clock, and no empty space above the keyboard. Then tap the fields of Log in and Create exercise. Compare once with the app of today, where the fault can be seen.
7. **Set done:** turn on the rest timer, enter reps and weight, and press the icon at the right edge above the keyboard. The keyboard closes and the rest starts. Is it easy to reach with the thumb, and do you see that it ends the set? If not, say what you would change.
8. Fill in the table. If neither (a) nor (b) shows the glass, or the keyboard still leaves a gap, stop: the Architecture changes first.
9. `sdlc/run --plan PLAN-010 confirm TASK-1`.

## Outputs
| What | Name | Where |
|---|---|---|
| Comparison with `main` | 7d86f67 (2026-12-30): three small differences, in CP-010 v4, UXD-010 v3, ARCH-010 v3, TST-010 v4 and PLAN-010 v3, approved 2026-12-30 | this table |
| Settings of the run | parallel_briefs: BRF-010, fast-lane numbers 200-249 | sdlc/run.yaml |
| iPhone and iOS version | iPhone 17 Pro Max, iOS 27.2.1 (as noted for the rest timer's trial of the same day) | this table |
| The bar shows the glass | yes, with a background of its own (a); (b) looks the same and isn't needed. Tibi, 2026-12-30: "a and b looks the same. looks ok though". No set can be read through it (simulator, iOS 27.3; nothing else reported on the iPhone) | this table |
| Reduced transparency | works, but a thin line shows across the top of the bar, below the clock, and the buttons get borders. Tibi: "looks worse, with the lines and borders around the buttons and bar". **For the task that builds the bar:** no line. It isn't part of the bar: iOS draws it at the edge of the clock area for this setting, and hiding that effect (`topEdgeEffect.hidden` on the scroll view that Compose puts over the screen) removed it in a simulator with iOS 27.3. The dark buttons with thin rims are how iOS draws glass buttons with this setting (seen in the simulator too); they stay | this table |
| Set done | the rest starts, the icon is easy to reach and understood. Tibi: "yes, rest starts", feels ok | this table |
| The keyboard | nothing under the clock and no gap, at the top, the middle and the end and in the two forms. Tibi: "no, looks ok" | this table |

The trial: branch `trial/log-workout-bar`, commit a6490975, only on the Mac mini. It isn't merged.
