# Workout calendar — Architecture

## Operations
| Operation | Method and path | Covers |
|---|---|---|
| `listWorkouts` | `GET /workouts` | CP-001/US-8.AC-1, CP-001/US-8.AC-2, CP-001/US-8.AC-5, CP-001/US-11.AC-1 |
| `getWorkout` | `GET /workouts/{workoutId}` | CP-001/US-2.AC-4, CP-001/US-4.AC-3, CP-001/US-8.AC-4 |

## Design

<!-- from: ARCH-002#d-4 -->
### <a id="d-4"></a>D-4: Layout mode from the window width, wide only on the web
- **Decision:** The signed-in shell reads the width it is given. `LayoutMode.Wide` applies when `allowWide` is true (only the web entry point sets it) and the width is at least 1024 dp, which on the web is 1024 CSS px ([CP-002/BR-4](../../artifacts/visual-refresh/CP-002.md#br-4)); in every other case it is `Phone`. The mode is recomputed when the window is resized, so 1023 px gives `Phone` and 1024 px gives `Wide`. In `Phone` the navigation bar is at the bottom; in `Wide` it is a rail on the left, and the Calendar screen shows the month and the day panel side by side, the panel scrolling when its workout is taller than the window ([CP-002/US-6.AC-5](../../artifacts/visual-refresh/CP-002.md#us-6-ac-5)).
- **Alternatives:** A width test on every platform (a wide tablet or a phone in landscape would switch layouts, which the Change proposal puts out of scope, [CP-002/US-6](../../artifacts/visual-refresh/CP-002.md#us-6)); a separate web screen set (two sets of screens to keep in step).
- **Consequences:** One shell, one navigation component with two placements, one calendar with an optional panel. The day panel selects today when the screen opens ([CP-002/US-6.AC-4](../../artifacts/visual-refresh/CP-002.md#us-6-ac-4)). The ui-level tests set the width in the test window; end-to-end tests set the browser window size.

<!-- from: ARCH-002#d-6 -->
### <a id="d-6"></a>D-6: The today mark is a ring plus a label
- **Decision:** Today's day cell gets a ring (a 2 dp outline in the theme's `focus` colour, a shape that other cells don't have) and the accessibility label suffix ", Today" ([CP-002/US-5.AC-1](../../artifacts/visual-refresh/CP-002.md#us-5-ac-1)). Today is computed from `LocalClock` and `LocalTimeZone` (`AppTime.kt`), so it is the date in the user's time zone and ui tests set it with the fixed clock.
- **Alternatives:** A filled cell in the accent colour (colour alone, and a filled cell hides the dots); a "T" in the cell (a new visible word).
- **Consequences:** The ring is not the cell's selected state: a selected cell shows a filled border of its own in the theme's `accent` colour, so a selected today shows both. The day cell's dots stay on the theme's `surface` colour, where the contrast of every muscle-group colour is computed ([D-7](../../artifacts/visual-refresh/ARCH-002.md#d-7)).

<!-- from: ARCH-002#d-7 -->
### <a id="d-7"></a>D-7: Muscle-group colours come from the theme
- **Decision:** The six dot colours are the theme's `categories`, in the order of [CP-001/BR-5](../../artifacts/fitness-tracker/CP-001.md#br-5). Each is checked by `check_ux.py` for 3:1 contrast against the `surface` colour and for being distinct from the other five ([CP-002/BR-1](../../artifacts/visual-refresh/CP-002.md#br-1), [CP-002/NFR-1](../../artifacts/visual-refresh/CP-002.md#nfr-1)). Day cells and legend entries draw their dots on `surface`. The 1 dp `#1C1B1F` outline and the Okabe-Ito hex values of ARCH-001 §7 end with the light theme (core's `#000000` has no contrast on dark); the dots keep the text in the cell's label and the legend, so they are still not colour alone.
- **Alternatives:** Keep the Okabe-Ito colours with a light outline (some colours would still fail 3:1 against dark, and the outline hides the shape of the small dot); two palettes (a light theme the Brief rules out).
- **Consequences:** The colours are the UX design's choice, the PM approves them with the theme, and a failing pair stops the UX design at its own gate, not at the code.
