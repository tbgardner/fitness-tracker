# Workout calendar — Architecture

## Operations
| Operation | Method and path | Covers |
|---|---|---|
| `listWorkouts` | `GET /workouts` | CP-001/US-8.AC-1, CP-001/US-8.AC-2, CP-001/US-8.AC-5, CP-001/US-11.AC-1 |
| `getWorkout` | `GET /workouts/{workoutId}` | CP-001/US-2.AC-4, CP-001/US-4.AC-3, CP-005/US-3.AC-6, CP-005/US-5.AC-2, CP-005/US-7.AC-1 |

## Design

<!-- from: ARCH-002#d-4 -->
### <a id="d-4"></a>D-4: Layout mode from the window width, wide only on the web
- **Decision:** The signed-in shell reads the width it is given. `LayoutMode.Wide` applies when `allowWide` is true (only the web entry point sets it) and the width is at least 1024 dp, which on the web is 1024 CSS px ([CP-002/BR-4](../../archive/visual-refresh/CP-002.md#br-4)); in every other case it is `Phone`. The mode is recomputed when the window is resized, so 1023 px gives `Phone` and 1024 px gives `Wide`. In `Phone` the navigation bar is at the bottom; in `Wide` it is a rail on the left, and the Calendar screen shows the month and the day panel side by side, the panel scrolling when its workout is taller than the window ([CP-002/US-6.AC-5](../../archive/visual-refresh/CP-002.md#us-6-ac-5)).
- **Alternatives:** A width test on every platform (a wide tablet or a phone in landscape would switch layouts, which the Change proposal puts out of scope, [CP-002/US-6](../../archive/visual-refresh/CP-002.md#us-6)); a separate web screen set (two sets of screens to keep in step).
- **Consequences:** One shell, one navigation component with two placements, one calendar with an optional panel. The day panel selects today when the screen opens ([CP-002/US-6.AC-4](../../archive/visual-refresh/CP-002.md#us-6-ac-4)). The ui-level tests set the width in the test window; end-to-end tests set the browser window size.

<!-- from: ARCH-002#d-6 -->
### <a id="d-6"></a>D-6: The today mark is a ring plus a label
- **Decision:** Today's day cell gets a ring (a 2 dp outline in the theme's `focus` colour, a shape that other cells don't have) and the accessibility label suffix ", Today" ([CP-002/US-5.AC-1](../../archive/visual-refresh/CP-002.md#us-5-ac-1)). Today is computed from `LocalClock` and `LocalTimeZone` (`AppTime.kt`), so it is the date in the user's time zone and ui tests set it with the fixed clock.
- **Alternatives:** A filled cell in the accent colour (colour alone, and a filled cell hides the dots); a "T" in the cell (a new visible word).
- **Consequences:** The ring is not the cell's selected state: a selected cell shows a filled border of its own in the theme's `accent` colour, so a selected today shows both. The day cell's dots stay on the theme's `surface` colour, where the contrast of every muscle-group colour is computed ([D-7](../../archive/visual-refresh/ARCH-002.md#d-7)).

<!-- from: ARCH-002#d-7 -->
### <a id="d-7"></a>D-7: Muscle-group colours come from the theme
- **Decision:** The six dot colours are the theme's `categories`, in the order of [CP-001/BR-5](../../archive/fitness-tracker/CP-001.md#br-5). Each is checked by `check_ux.py` for 3:1 contrast against the `surface` colour and for being distinct from the other five ([CP-002/BR-1](../../archive/visual-refresh/CP-002.md#br-1), [CP-002/NFR-1](../../archive/visual-refresh/CP-002.md#nfr-1)). Day cells and legend entries draw their dots on `surface`. The 1 dp `#1C1B1F` outline and the Okabe-Ito hex values of ARCH-001 §7 end with the light theme (core's `#000000` has no contrast on dark); the dots keep the text in the cell's label and the legend, so they are still not colour alone.
- **Alternatives:** Keep the Okabe-Ito colours with a light outline (some colours would still fail 3:1 against dark, and the outline hides the shape of the small dot); two palettes (a light theme the Brief rules out).
- **Consequences:** The colours are the UX design's choice, the PM approves them with the theme, and a failing pair stops the UX design at its own gate, not at the code.

<!-- from: ARCH-005 §3.2 "Calendar" -->
| Screen | Control | Text |
|---|---|---|
| Calendar | Start button | "Log workout", or "Continue workout" while there is an unfinished workout (UXD); disabled while a save runs. It is the only button with this text on the screen, in the empty month and in the day panel too |
| Calendar | Month header | "<Month> <yyyy>" between two buttons with the accessibility labels "Previous month" and "Next month"; these words are not drawn |
| Calendar | Day cell | ARCH-002's label with one more part after the dots and before ", Today": ", Saving", ", Not saved" or ", Unsaved changes", for example "Calendar day 2026-12-25, Not saved, Today" |
| Calendar | Workout of the selected day, on every layout | A group "Workout <HH:mm>" that opens the workout; it holds the time, each exercise's name and each set's text |
| Calendar | Text of a set | "<reps> × <weight>", for example "5 × 105"; with added weight 0 "<reps> reps", for example "8 reps" ("1 rep") |
| Calendar | Drop | The group "Drop set" around the set and its drops; the arrow between them has no label |
| Calendar | Workout being saved | "Saving workout…" (UXD), then "<HH:mm> · <exercise names>" |
| Calendar | Workout not saved | "Not saved", "Try again", "Open workout" (UXD) |
| Calendar | Workout with unsaved changes | "Unsaved changes" (UXD), above its saved sets |
| Calendar | Sets that can't be loaded | The existing load error message (string resource) under the exercise names |
| Calendar | Empty month | "No workouts this month", without a button |

<!-- from: ARCH-005 §3.2 "Calendar, wide layout" -->
| Screen | Control | Text |
|---|---|---|
| Calendar, wide layout | Day panel | The day as its heading, "<day> <Month>", for example "25 December"; for a day without a workout "No workouts on this day" (UXD) |

<!-- from: ARCH-005#d-4 -->
### <a id="d-4"></a>D-4: One place for the text of a set and for the PR order
- **Decision:** [COMP-1](../../artifacts/logging-and-calendar/ARCH-005.md#comp-1) gets the function that writes a set as "5 × 105" or "8 reps", used by the calendar, previous performance and the PR list, and the PR order of [CP-005/BR-4](../../artifacts/logging-and-calendar/CP-005.md#br-4): highest score, then, only when the score is 0, most reps, then earliest instant, then lowest set number. Drops take part like any set.
- **Alternatives:** Each screen writes its own text (three places to differ); a score that counts body weight (not asked for, and the weight isn't known).
- **Consequences:** The PR order changes nothing for sets with a weight.

<!-- from: ARCH-005#d-6 -->
### <a id="d-6"></a>D-6: One keeper owns the drafts and the one running save
- **Decision:** The workout keeper lives above the screens, so leaving a screen never cancels a save. "Save workout" runs the shared validators; if they pass, the state becomes `saving`, the draft is written, the calendar is shown on the workout's month with its day selected, and only then the request starts, so [CP-005/NFR-2](../../artifacts/logging-and-calendar/CP-005.md#nfr-2) doesn't depend on the network.
  - **Success:** the draft is removed and the workout in the answer is shown on its day without another request; the month is loaded again behind it.
  - **Failure:** any other answer, no connection, or 15 seconds without an answer: `notSaved`, with the error code if there is one. "Try again" sends the same draft with the same id.
  - **Start:** a draft found in `saving` belongs to a save whose end is unknown. The keeper calls getWorkout with its id: the same content means saved, and the draft is removed; anything else, also no answer, means `notSaved` ([CP-005/US-3.AC-6](../../artifacts/logging-and-calendar/CP-005.md#us-3-ac-6)).
  - **After a lost answer** the server's list can hold the workout of a `notSaved` new draft. The calendar shows it once, as "Not saved", by the id they share.
  - **One save at a time.** While it runs, "Log workout" is disabled ([CP-005/US-3.AC-7](../../artifacts/logging-and-calendar/CP-005.md#us-3-ac-7)) and an opened saved workout can be read but not changed ([Q-1](../../artifacts/logging-and-calendar/ARCH-005.md#q-1)).
  - **A second saved workout:** the first change in it is held back while another edit draft exists, and the question of [CP-005/US-1.AC-10](../../artifacts/logging-and-calendar/CP-005.md#us-1-ac-10) is shown. "Save changes" saves the other draft and then lets the change through; if that save fails, the question stays with the error.
- **Alternatives:** The operating system's background jobs (WorkManager, background URL sessions: two platform libraries and none for the web, for a save that takes a second); a queue of several unsaved workouts (the Change proposal allows one of each kind).
- **Consequences:** If the app is closed during a save, the request may or may not arrive; the check at the start tells which. No retry runs by itself: the user chooses "Try again", as [CP-005/US-3.AC-4](../../artifacts/logging-and-calendar/CP-005.md#us-3-ac-4) says.

<!-- from: ARCH-005#d-7 -->
### <a id="d-7"></a>D-7: A day's sets are read when the day is selected
- **Decision:** On every layout the selected day loads each of its workouts with getWorkout, as the wide day panel does today, and keeps them in memory for the session until a save or a deletion changes them. If one fails, its row keeps the exercise names from listWorkouts, shows the error and still opens ([CP-005/US-7.AC-2](../../artifacts/logging-and-calendar/CP-005.md#us-7-ac-2)).
- **Alternatives:** Put all sets into listWorkouts (up to 62 days of sets for one selected day, against the response time of [CP-001/NFR-1](../../archive/fitness-tracker/CP-001.md#nfr-1)); a new operation per day (a contract change that saves at most a request or two).
- **Consequences:** One small request per workout of the selected day; no contract change.

<!-- from: ARCH-005#d-9 -->
### <a id="d-9"></a>D-9: The wide workout screen reuses the phone's parts
- **Decision:** In `LayoutMode.Wide` ([ARCH-002/D-4](../../archive/visual-refresh/ARCH-002.md#d-4): 1024 px or more, web only) the exercise cards go into two columns, left to right, then down, and the exercise picker is shown as a column of 304 px at the right, with its own scrolling, instead of over the screen. The content is at most 1200 px wide. The draft lives in the keeper, not in the layout, so a change of the window's width only draws the same draft again ([CP-005/US-9.AC-3](../../artifacts/logging-and-calendar/CP-005.md#us-9-ac-3)). On Calendar the month is 560 px wide and the day panel takes the rest.
- **Alternatives:** Two wide columns with the picker over the screen (UXD-005 Q-1, option 2: the same parts, only the placement differs); a table like a spreadsheet for desktop (a second workout screen to keep in step).
- **Consequences:** One workout screen with two placements. Keyboard order follows the columns' order: card by card.
