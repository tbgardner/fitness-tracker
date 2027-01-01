# Workout logging — Architecture

## Operations
| Operation | Method and path | Covers |
|---|---|---|
| `listExercises` | `GET /exercises` | CP-001/US-6.AC-1, CP-001/US-6.AC-3, CP-001/US-6.AC-4, CP-001/US-7.AC-2, CP-005/US-4.AC-1, CP-005/US-4.AC-11 |
| `createExercise` | `POST /exercises` | CP-001/US-7.AC-1, CP-001/US-7.AC-3, CP-001/US-7.AC-4, CP-001/US-7.AC-5, CP-001/US-7.AC-6, CP-001/US-7.AC-7, CP-001/US-7.AC-8, CP-001/US-7.AC-9 |
| `getPreviousPerformance` | `GET /exercises/{exerciseId}/previous-performance` | CP-001/US-5.AC-1, CP-001/US-5.AC-3, CP-001/US-5.AC-4, CP-001/US-2.AC-4, CP-005/US-4.AC-5 |
| `listWorkouts` | `GET /workouts` | CP-001/US-8.AC-1, CP-001/US-8.AC-2, CP-001/US-8.AC-5, CP-001/US-11.AC-1 |
| `createWorkout` | `POST /workouts` | CP-001/US-4.AC-1, CP-001/US-4.AC-3, CP-001/US-4.AC-5, CP-001/US-4.AC-6, CP-001/US-4.AC-8, CP-001/US-4.AC-9, CP-001/US-4.AC-10, CP-001/US-4.AC-11, CP-005/US-2.AC-6, CP-005/US-2.AC-7, CP-005/US-3.AC-2, CP-005/US-3.AC-4, CP-005/US-3.AC-5, CP-005/US-4.AC-2, CP-005/US-4.AC-3, CP-005/US-4.AC-6, CP-005/US-5.AC-2, CP-005/US-5.AC-8, CP-006/US-1.AC-6, CP-006/US-7.AC-1, CP-006/US-7.AC-3 |
| `getWorkout` | `GET /workouts/{workoutId}` | CP-001/US-2.AC-4, CP-001/US-4.AC-3, CP-005/US-3.AC-6, CP-005/US-5.AC-2, CP-005/US-7.AC-1, CP-006/US-7.AC-1, CP-006/US-7.AC-2, CP-006/US-7.AC-4, CP-006/US-7.AC-5 |
| `updateWorkout` | `PUT /workouts/{workoutId}` | CP-001/US-10.AC-1, CP-001/US-10.AC-2, CP-001/US-2.AC-4, CP-001/US-4.AC-9, CP-001/US-4.AC-10, CP-001/US-4.AC-11, CP-005/US-2.AC-6, CP-005/US-2.AC-7, CP-005/US-3.AC-4, CP-005/US-5.AC-3, CP-005/US-5.AC-5, CP-005/US-5.AC-6, CP-006/US-1.AC-6, CP-006/US-7.AC-6 |
| `deleteWorkout` | `DELETE /workouts/{workoutId}` | CP-001/US-11.AC-1, CP-001/US-2.AC-4 |
| `listPersonalRecords` | `GET /personal-records` | CP-001/US-9.AC-2, CP-001/US-9.AC-4, CP-005/US-4.AC-5, CP-005/US-4.AC-7, CP-005/US-4.AC-8, CP-005/US-4.AC-9, CP-005/US-4.AC-10, CP-005/US-5.AC-7 |
| `getRestSettings` | `GET /rest-settings` | CP-006/US-1.AC-1, CP-006/US-1.AC-2, CP-006/US-6.AC-1, CP-006/US-6.AC-2, CP-006/US-6.AC-4, CP-006/US-6.AC-7 |
| `setRestTimer` | `PUT /rest-settings/timer` | CP-006/US-1.AC-2 |
| `setRestTime` | `PUT /rest-settings/exercises/{exerciseId}` | CP-006/US-6.AC-3, CP-006/US-6.AC-4, CP-006/US-6.AC-5, CP-006/US-6.AC-6 |

## Design

<!-- from: ARCH-001#d-6 -->
### <a id="d-6"></a>D-6: Derived views computed on read ([CP-001/BR-9](../../archive/fitness-tracker/CP-001.md#br-9))
- **Decision:** No stored PRs or calendar values. Each workout write also writes one *performance item* per exercise (that exercise's sets in that workout), in the same DynamoDB transaction. PRs and previous performance are computed from these items on every request using [COMP-1](../../archive/fitness-tracker/ARCH-001.md#comp-1).
- **Alternatives:** store PR values and update them on writes (complex on edit/delete of the PR set, risk of stale values).
- **Consequences:** edits and deletions are always reflected immediately ([CP-001/US-9.AC-4](../../archive/fitness-tracker/CP-001.md#us-9-ac-4)). A transaction holds at most 100 items, which caps the size of a workout — see [Q-3](../../archive/fitness-tracker/ARCH-001.md#q-3).

<!-- from: ARCH-001#d-8 -->
### <a id="d-8"></a>D-8: Time stored as local date-time with offset
- **Decision:** A workout stores `performedAt` as an ISO 8601 date-time with the user's UTC offset (e.g. `2026-11-19T18:30:00+02:00`) and a derived `localDate` (`2026-11-19`). The calendar groups by `localDate`; ordering uses the UTC instant.
- **Alternatives:** UTC only (a late-evening workout can land on the wrong calendar day).
- **Consequences:** satisfies [CP-001/NFR-10](../../archive/fitness-tracker/CP-001.md#nfr-10); the future-date check ([CP-001/BR-10](../../archive/fitness-tracker/CP-001.md#br-10)) compares UTC instants on the server, allowing 5 minutes of clock difference.

<!-- from: ARCH-002#d-8 -->
### <a id="d-8"></a>D-8: Previous performance in its own column, wrapping instead of clipping
- **Decision:** A set row has three columns, previous performance, reps and weight, with column weights, and the numbers in the theme's fixed-width figures. A cell that does not fit its column wraps to a second line; it is never clipped, ellipsised or scrolled sideways ([CP-002/US-4.AC-4](../../archive/visual-refresh/CP-002.md#us-4-ac-4)), at 360 dp and at the longest value ("5 × 1000" or longer, with the unit). Column headings are visible text hidden from accessibility, so no test locator changes.
- **Alternatives:** A horizontally scrolling row (the Change proposal says no sideways scrolling); shrinking the text to fit (below the theme's body size, which the contrast and size rules of the theme assume).
- **Consequences:** Rows can be two lines tall for a long value. The labels of ARCH-001 §3.2 for the three cells stay, so the existing log-workout tests keep finding their nodes.

<!-- from: ARCH-005 §3.1 -->
**Draft store in [COMP-1](../../artifacts/logging-and-calendar/ARCH-005.md#comp-1)** (`shared/draft`):

| Operation | Input | Result |
|---|---|---|
| read | user id | the kept drafts of that user: at most one *new* and one *edit* draft |
| write | user id, draft | replaces the draft of the same kind |
| remove | user id, kind | that draft is gone |
| clear | user id | nothing of that user is left on the device |

A draft holds: `format` (1), the kind, the workout's id, date and time as typed with the moment it was opened, the exercises (id, name, muscle groups, `bodyweight`, so that it opens without a connection), every set as typed with its drop mark, for an edit draft the saved workout it started from, and the state: `editing`, `saving` or `notSaved` with the error code, if the server gave one. `SecureTokenStorage` stays for tokens only. Tests use `InMemoryDraftStore`.

**Workout keeper in [COMP-2](../../artifacts/logging-and-calendar/ARCH-005.md#comp-2)** (`app/workouts`, common code, so [COMP-3](../../artifacts/logging-and-calendar/ARCH-005.md#comp-3) uses it too): created per signed-in session above the screens. It publishes the two drafts with their states; the screens change drafts only through it.

**API client:** createWorkout, updateWorkout and getWorkout have a time limit of 15 seconds ([Q-2](../../artifacts/logging-and-calendar/ARCH-005.md#q-2)).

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

<!-- from: ARCH-005 §3.2 "Log workout" -->
| Screen | Control | Text |
|---|---|---|
| Log workout | Heading of an edit draft | "This workout has unsaved changes." (UXD) |
| Log workout | Message after a failed save (string resource `workout_error_not_saved`) | A line above the date that says the workout was not saved; for `FUTURE_DATE` the existing message about the date instead |
| Log workout | Buttons | "Add set" (accessibility label "Add set to <exercise name>", unchanged), "Add exercise", "Discard workout" for a new workout, "Discard changes" for a saved one with unsaved changes (UXD) |
| Log workout | Column headings | "Previous", "Reps", "kg", or "+ kg" for a bodyweight exercise; hidden from the accessibility tree as before |
| Log workout | Fields of a set | "<exercise name> set <n> reps", "<exercise name> set <n> weight (kg)", and for a bodyweight exercise "<exercise name> set <n> added weight (kg)"; accessibility labels, not drawn |
| Log workout | Drop button, from set 2 on | Drawn "Drop"; accessibility label "<exercise name> set <n> is a drop of set <n - 1>", with an on/off state |
| Log workout | Previous performance | The text of a set as on the calendar; its label "Previous performance set <n>" is unchanged |

<!-- from: ARCH-005 §3.2 "Discard workout" -->
| Screen | Control | Text |
|---|---|---|
| Discard workout | Confirmation | Heading "Discard this workout?", buttons "Discard workout", "Cancel"; the line under the heading as in UXD-005 §5 |

<!-- from: ARCH-005 §3.2 "Discard changes" -->
| Screen | Control | Text |
|---|---|---|
| Discard changes | Confirmation | Heading "Discard your changes?", buttons "Discard changes", "Cancel" |

<!-- from: ARCH-005 §3.2 "Other unsaved changes" -->
| Screen | Control | Text |
|---|---|---|
| Other unsaved changes | Question | Heading "Save your other changes first?", a line that names the other workout's day, for example "You have unsaved changes in your workout of 8 December.", buttons "Save changes", "Discard changes", "Cancel" |

<!-- from: ARCH-005 §3.2 "Log out" -->
| Screen | Control | Text |
|---|---|---|
| Log out | Confirmation | Heading "Log out and discard your workout?", buttons "Log out and discard", "Cancel" |

<!-- from: ARCH-005 §3.2 "Exercise picker" -->
| Screen | Control | Text |
|---|---|---|
| Exercise picker | Card | The name, then the muscle groups, "<Main>, <secondary>", for example "Back, arms"; for a custom exercise followed by " · Custom" (UXD). The muscle picture has no label |
| Exercise picker | Details button | An icon with the accessibility label "Details of <exercise name>" (unchanged) |

<!-- from: ARCH-005 §3.2 "Workout, wide layout" -->
| Screen | Control | Text |
|---|---|---|
| Workout, wide layout | Exercise list | Heading "Add exercise" above the picker's own controls |

<!-- from: ARCH-005#d-1 -->
### <a id="d-1"></a>D-1: The client makes the workout's id, and a repeated create replaces
- **Decision:** When a new workout is first entered, the app makes a random UUID for it, keeps it in the draft and sends it as `id` with createWorkout. The backend puts the workout item with the condition that the key doesn't exist. If it does, the stored workout is the caller's own from an earlier try, as the key holds the user id: the backend replaces it through the same path as updateWorkout and answers 201 with the stored workout ([CP-005/BR-6](../../artifacts/logging-and-calendar/CP-005.md#br-6), [CP-005/US-3.AC-5](../../artifacts/logging-and-calendar/CP-005.md#us-3-ac-5)). An `id` that is no UUID answers 422; a request without one works as today.
- **Alternatives:** An idempotency key with stored answers (another item to keep and expire, and it repeats the old answer when the user has changed the workout since); PUT that creates (updateWorkout would no longer answer 404 for a deleted workout); let the client look for a similar workout before a retry (a guess).
- **Consequences:** The newest content wins, also when the user corrected a set between two tries. One extra read, only on a repeat. Ids of other users are never seen: the same UUID in another account is another key.

<!-- from: ARCH-005#d-2 -->
### <a id="d-2"></a>D-2: A drop is a mark on a set
- **Decision:** A set gets `drop`, left out when false, in the contract, in the stored sets of the workout item and of the performance item. The position rule is written once in [COMP-1](../../artifacts/logging-and-calendar/ARCH-005.md#comp-1): after empty sets are left out or a set is removed, the first set's mark is taken off and every other mark stays. That gives [CP-005/US-5.AC-5](../../artifacts/logging-and-calendar/CP-005.md#us-5-ac-5) and [CP-005/US-5.AC-6](../../artifacts/logging-and-calendar/CP-005.md#us-5-ac-6) without storing which set a drop belongs to. The backend refuses a mark on a first set with 422 on that field.
- **Alternatives:** Nested drops inside a set (a drop is a set of its own with a number and a PR, [CP-005/BR-5](../../artifacts/logging-and-calendar/CP-005.md#br-5), and every reader would have to flatten them); a group id per drop set (more to keep consistent on every removal).
- **Consequences:** Stored sets without the attribute read as no drop, so old workouts need no migration ([CP-005/NFR-3](../../artifacts/logging-and-calendar/CP-005.md#nfr-3)). An app build from before this change refuses properties it doesn't know: it can't show a workout with a drop, nor the exercise list, which now has `bodyweight` (§13).

<!-- from: ARCH-005#d-3 -->
### <a id="d-3"></a>D-3: Bodyweight exercises are the old ids under new names
- **Decision:** ARCH-005-catalogue.yaml renames `weighted-pull-up`, `weighted-chin-up` and `weighted-dip` to Pull-Up, Chin-Up and Dip, adds `push-up`, and marks the four with `bodyweight: true`. Names are read from the catalogue at every request, so earlier sets, their previous performance and PRs belong to the new names at once ([CP-005/US-4.AC-5](../../artifacts/logging-and-calendar/CP-005.md#us-4-ac-5)). `weightKg` holds the added weight. The shared validators take the exercise's kind: weight 0 is valid only for a bodyweight exercise ([CP-005/BR-2](../../artifacts/logging-and-calendar/CP-005.md#br-2)). The backend reads the kind from its bundled catalogue, never from the request; a custom exercise is never one.
- **Alternatives:** New ids and a migration of stored sets (a rewrite of users' data for a name); an alias table (a second place to look up on every read); a separate `addedWeightKg` (two weight fields, and every score and screen would choose between them).
- **Consequences:** The id says "weighted" for good; it is never shown. A custom exercise with one of the four names from before stays as it is and is told apart by "Custom" ([CP-005/US-4.AC-11](../../artifacts/logging-and-calendar/CP-005.md#us-4-ac-11)); the check for new custom names uses the catalogue's names, so it refuses the four from the same deployment on.

<!-- from: ARCH-005#d-4 -->
### <a id="d-4"></a>D-4: One place for the text of a set and for the PR order
- **Decision:** [COMP-1](../../artifacts/logging-and-calendar/ARCH-005.md#comp-1) gets the function that writes a set as "5 × 105" or "8 reps", used by the calendar, previous performance and the PR list, and the PR order of [CP-005/BR-4](../../artifacts/logging-and-calendar/CP-005.md#br-4): highest score, then, only when the score is 0, most reps, then earliest instant, then lowest set number. Drops take part like any set.
- **Alternatives:** Each screen writes its own text (three places to differ); a score that counts body weight (not asked for, and the weight isn't known).
- **Consequences:** The PR order changes nothing for sets with a weight.

<!-- from: ARCH-005#d-5 -->
### <a id="d-5"></a>D-5: Drafts are kept in app-private storage, per account
- **Decision:** One JSON document per user id. Android: a file in the app's no-backup folder. iOS: a file in Application Support with complete-until-first-unlock protection, left out of backups. Web: `localStorage` under `fiare.drafts.<user id>`, because session storage ends with the tab, which [CP-005/US-1.AC-1](../../artifacts/logging-and-calendar/CP-005.md#us-1-ac-1) forbids. A change is written at most 250 ms after it was made, and at once when a field or the screen is left or the app goes to the background. A draft that equals its start (a new workout without exercises and with an unchanged date, an edit equal to the saved workout) is removed, so nothing is kept for a workout that was only looked at ([CP-005/US-1.AC-3](../../artifacts/logging-and-calendar/CP-005.md#us-1-ac-3)). "Log out" and account deletion call clear for that user; a session that ends by itself does not ([CP-005/US-1.AC-7](../../artifacts/logging-and-calendar/CP-005.md#us-1-ac-7)).
- **Alternatives:** Keep drafts on the server (sends an unsaved workout, against [CP-005/NFR-4](../../artifacts/logging-and-calendar/CP-005.md#nfr-4), and needs a connection); a client database such as SQLDelight or IndexedDB (a dependency for one small document); the tokens' secure storage (made for small secrets, and on the web it ends with the tab).
- **Consequences:** No new dependency. On the web, someone with the same browser profile could read the document with developer tools, as with any site data; the app never shows it to another account. After a browser tab is closed the user logs in again, as today, and then finds the workout. A document with an unknown `format` or that can't be read is ignored and removed, never a crash.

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

<!-- from: ARCH-005#d-8 -->
### <a id="d-8"></a>D-8: The muscle picture is drawn from shapes
- **Decision:** One composable draws front and back from a fixed set of simple shapes, each belonging to a muscle group or to none, with the colours of the theme: the main group at full strength, the secondary one at the theme's `secondary_opacity`, the rest in `neutral`. It is hidden from the accessibility tree; the card's text carries the groups ([CP-005/US-6.AC-4](../../artifacts/logging-and-calendar/CP-005.md#us-6-ac-4)). The shapes are those of the mockups in UXD-005.
- **Alternatives:** One image per exercise (60 images, none for custom exercises); one image per pair of groups (36 images); a third-party anatomy picture set (a licence and a download size).
- **Consequences:** Custom exercises get a picture without extra work ([CP-005/US-6.AC-2](../../artifacts/logging-and-calendar/CP-005.md#us-6-ac-2)). The six groups are coarse: "arms" is the whole arm.

<!-- from: ARCH-005#d-9 -->
### <a id="d-9"></a>D-9: The wide workout screen reuses the phone's parts
- **Decision:** In `LayoutMode.Wide` ([ARCH-002/D-4](../../archive/visual-refresh/ARCH-002.md#d-4): 1024 px or more, web only) the exercise cards go into two columns, left to right, then down, and the exercise picker is shown as a column of 304 px at the right, with its own scrolling, instead of over the screen. The content is at most 1200 px wide. The draft lives in the keeper, not in the layout, so a change of the window's width only draws the same draft again ([CP-005/US-9.AC-3](../../artifacts/logging-and-calendar/CP-005.md#us-9-ac-3)). On Calendar the month is 560 px wide and the day panel takes the rest.
- **Alternatives:** Two wide columns with the picker over the screen (UXD-005 Q-1, option 2: the same parts, only the placement differs); a table like a spreadsheet for desktop (a second workout screen to keep in step).
- **Consequences:** One workout screen with two placements. Keyboard order follows the columns' order: card by card.

<!-- from: ARCH-005 §5.1 -->
| Entity | Fields | Notes |
|---|---|---|
| Set | reps, weightKg, drop | `weightKg` ≥ 0; 0 only for a bodyweight exercise, where it is the added weight ([D-3](../../artifacts/logging-and-calendar/ARCH-005.md#d-3)). `drop` is new ([D-2](../../artifacts/logging-and-calendar/ARCH-005.md#d-2)) |
| Drop set | not stored | A set and the marked sets directly after it, worked out when shown |
| Exercise | as in ARCH-001 §5.1, plus bodyweight | From the catalogue only |
| Unfinished workout, unsaved changes, "Not saved" | the draft of §3.1 | On the device only ([D-5](../../artifacts/logging-and-calendar/ARCH-005.md#d-5)) |
| Empty set | not stored | Left out before the request is built ([CP-005/BR-3](../../artifacts/logging-and-calendar/CP-005.md#br-3)) |
| Muscle picture | not stored | Drawn ([D-8](../../artifacts/logging-and-calendar/ARCH-005.md#d-8)) |
| Workout, WorkoutExercise, PerformanceItem | as in ARCH-001 §5.1 | Their sets carry `drop`; the workout's id comes from the client ([D-1](../../artifacts/logging-and-calendar/ARCH-005.md#d-1)) |

<!-- from: ARCH-005 §5.2 -->
The table `fitness-<env>`, its keys and its index are unchanged. Inside the `sets` lists of the workout and performance items a set may have the attribute `drop` (BOOL), written only when true. Nothing is migrated: items without it read as before ([CP-005/NFR-3](../../artifacts/logging-and-calendar/CP-005.md#nfr-3)). On the device: one JSON document per user ([D-5](../../artifacts/logging-and-calendar/ARCH-005.md#d-5)).

<!-- from: ARCH-005 §5.3 -->
| ID | Need | Implementation | Used by |
|---|---|---|---|
| <a id="ap-1"></a>AP-1 | Create a workout once per id | ARCH-001 AP-3 with the condition "must not exist" on the workout item; if it exists, ARCH-001 AP-2 and then the replacement of AP-3 | createWorkout ([D-1](../../artifacts/logging-and-calendar/ARCH-005.md#d-1)) |
| <a id="ap-2"></a>AP-2 | Replace a workout | ARCH-001 AP-3, unchanged | updateWorkout |
| <a id="ap-3"></a>AP-3 | One workout with its sets | ARCH-001 AP-2, unchanged | getWorkout |
| <a id="ap-4"></a>AP-4 | PR per exercise | ARCH-001 AP-5, with the order of [D-4](../../artifacts/logging-and-calendar/ARCH-005.md#d-4) | listPersonalRecords |
| <a id="ap-5"></a>AP-5 | Previous performance | ARCH-001 AP-4, unchanged | getPreviousPerformance |
| <a id="ap-6"></a>AP-6 | Exercises | The bundled catalogue plus ARCH-001 AP-6 | listExercises |

<!-- from: ARCH-005 §7 -->
| Rule | Implemented in | Enforced at |
|---|---|---|
| [CP-005/BR-1](../../artifacts/logging-and-calendar/CP-005.md#br-1) | [COMP-1](../../artifacts/logging-and-calendar/ARCH-005.md#comp-1), [COMP-2](../../artifacts/logging-and-calendar/ARCH-005.md#comp-2), [COMP-3](../../artifacts/logging-and-calendar/ARCH-005.md#comp-3) | The draft store holds at most one draft of each kind per user ([D-5](../../artifacts/logging-and-calendar/ARCH-005.md#d-5)); the keeper asks before a second edit draft ([D-6](../../artifacts/logging-and-calendar/ARCH-005.md#d-6)). Dots, PRs and previous performance come from the server, which has no drafts |
| [CP-005/BR-2](../../artifacts/logging-and-calendar/CP-005.md#br-2) | [COMP-1](../../artifacts/logging-and-calendar/ARCH-005.md#comp-1), [COMP-6](../../artifacts/logging-and-calendar/ARCH-005.md#comp-6) | The set validator with the exercise's kind ([D-3](../../artifacts/logging-and-calendar/ARCH-005.md#d-3)), in the fields and again in the backend, which decides |
| [CP-005/BR-3](../../artifacts/logging-and-calendar/CP-005.md#br-3) | [COMP-1](../../artifacts/logging-and-calendar/ARCH-005.md#comp-1) | The function that builds the request from a draft; the backend never gets an empty set and refuses one as an invalid set |
| [CP-005/BR-4](../../artifacts/logging-and-calendar/CP-005.md#br-4) | [COMP-1](../../artifacts/logging-and-calendar/ARCH-005.md#comp-1), [COMP-6](../../artifacts/logging-and-calendar/ARCH-005.md#comp-6) | The PR order ([D-4](../../artifacts/logging-and-calendar/ARCH-005.md#d-4)), computed on read |
| [CP-005/BR-5](../../artifacts/logging-and-calendar/CP-005.md#br-5) | [COMP-1](../../artifacts/logging-and-calendar/ARCH-005.md#comp-1), [COMP-6](../../artifacts/logging-and-calendar/ARCH-005.md#comp-6) | The drop rule ([D-2](../../artifacts/logging-and-calendar/ARCH-005.md#d-2)); the limit of 50 sets counts drops because they are sets |
| [CP-005/BR-6](../../artifacts/logging-and-calendar/CP-005.md#br-6) | [COMP-2](../../artifacts/logging-and-calendar/ARCH-005.md#comp-2), [COMP-3](../../artifacts/logging-and-calendar/ARCH-005.md#comp-3), [COMP-6](../../artifacts/logging-and-calendar/ARCH-005.md#comp-6) | The id in the draft and the condition in the transaction ([D-1](../../artifacts/logging-and-calendar/ARCH-005.md#d-1)) |
| [CP-001/BR-7](../../archive/fitness-tracker/CP-001.md#br-7), [CP-001/BR-11](../../archive/fitness-tracker/CP-001.md#br-11), which CP-005 cites and `check_architecture.py` reads as `CP-005/BR-7` and `CP-005/BR-11` | [COMP-1](../../artifacts/logging-and-calendar/ARCH-005.md#comp-1), [COMP-6](../../artifacts/logging-and-calendar/ARCH-005.md#comp-6) | Unchanged validators, run after empty sets are left out |

<!-- from: ARCH-005 §8 -->
| Requirement | How it is met | Verification |
|---|---|---|
| [CP-005/NFR-1](../../artifacts/logging-and-calendar/CP-005.md#nfr-1) | The next set appears by itself; the calendar comes back at once | Timed by hand on a phone, before the first task and at acceptance |
| [CP-005/NFR-2](../../artifacts/logging-and-calendar/CP-005.md#nfr-2) | The calendar is shown before the request starts ([D-6](../../artifacts/logging-and-calendar/ARCH-005.md#d-6)) | A ui test whose API never answers |
| [CP-005/NFR-3](../../artifacts/logging-and-calendar/CP-005.md#nfr-3) | No migration; missing attributes have a fixed meaning (§5.2) | An integration test that writes items in the old form, taken from today's code, and reads them through the API |
| [CP-005/NFR-4](../../artifacts/logging-and-calendar/CP-005.md#nfr-4) | Drafts only in app-private storage, cleared by "Log out" and account deletion ([D-5](../../artifacts/logging-and-calendar/ARCH-005.md#d-5)) | ui tests that count requests before "Save workout" and read the store after both; a test with two users on one store |
| [CP-005/NFR-5](../../artifacts/logging-and-calendar/CP-005.md#nfr-5) | Words or a shape next to every colour (§3.2); controls of at least 48 dp as in UXD-005 §7 | The accessibility scan in every ui run; a screen-reader pass before release. This also keeps [CP-001/NFR-7](../../archive/fitness-tracker/CP-001.md#nfr-7), which `check_architecture.py` reads as `CP-005/NFR-7` |
| [CP-005/NFR-6](../../artifacts/logging-and-calendar/CP-005.md#nfr-6) | No new AWS resource; the tests use the fixed accounts that exist (§11.2) | §11; the monthly cost review |

<!-- from: ARCH-006 §3.1 -->
**Rules in [COMP-1](../../artifacts/rest-timer/ARCH-006.md#comp-1)** (`shared/rest`), pure functions that get the current time as an argument:

| Function | Result |
|---|---|
| is current | whether a new workout's date and time lies at most 12 hours before now ([CP-006/BR-1](../../artifacts/rest-timer/CP-006.md#br-1)) |
| rest time of an exercise | the own one, else the predefined one, else 60 seconds ([CP-006/BR-4](../../artifacts/rest-timer/CP-006.md#br-4)) |
| step | a rest time one step of 15 seconds up or down, held between 15 and 600 ([CP-006/BR-3](../../artifacts/rest-timer/CP-006.md#br-3)) |
| start, add, take off, restart, skip | the next state of the rest ([D-1](../../artifacts/rest-timer/ARCH-006.md#d-1)) |
| set times to keep | a workout's sets with or without their set times ([D-7](../../artifacts/rest-timer/ARCH-006.md#d-7)) |
| times between sets | for every set nothing, or the seconds since the set before and which set that was ([CP-006/BR-5](../../artifacts/rest-timer/CP-006.md#br-5)) |

**Timer store in [COMP-1](../../artifacts/rest-timer/ARCH-006.md#comp-1)** (`shared/rest`): one JSON document per user id with `format` (1), beside the drafts and in the same kind of place as [ARCH-005/D-5](../../artifacts/logging-and-calendar/ARCH-005.md#d-5). It holds:

| Part | Content |
|---|---|
| settings | the last RestSettings the server answered |
| pending | the changes that the server hasn't confirmed: the timer's state and own rest times, each with `changedAt` ([D-5](../../artifacts/rest-timer/ARCH-006.md#d-5)) |
| rest | the one rest of this account on this device, or none ([D-1](../../artifacts/rest-timer/ARCH-006.md#d-1)) |

Its operations are read, write and clear, as for drafts; a document that can't be read is ignored and removed. Tests use an in-memory one. One flag belongs to the device and not to an account: whether Fiare has asked for notifications ([D-4](../../artifacts/rest-timer/ARCH-006.md#d-4)).

**Rest keeper in [COMP-2](../../artifacts/rest-timer/ARCH-006.md#comp-2)** (`app/rest`, common code, so [COMP-3](../../artifacts/rest-timer/ARCH-006.md#comp-3) uses it too): created per signed-in session above the screens, next to the workout keeper. It publishes the settings and the rest; the screens change both only through it.

**Rest alert** (`app/rest`, one interface with a part per platform, handed to the app like the provider sheet):

| Operation | Meaning |
|---|---|
| state | whether alerts are: not asked, allowed, refused, allowed but possibly late (Android, [D-3](../../artifacts/rest-timer/ARCH-006.md#d-3)), or not available (web) |
| ask | shows the phone's question and returns the new state |
| schedule | end moment and exercise name; replaces the alert scheduled before |
| cancel | nothing is scheduled, and a shown alert is removed |
| open settings | the phone's settings page for the state above |
| vibrate | once; nothing on the web |

<!-- from: ARCH-006 §3.2 "Workout, rest running" -->
| Screen | Control | Text |
|---|---|---|
| Workout, rest running | Switch | "Rest timer" (UXD), with an on/off state; shown only in a current workout |
| Workout, rest running | Rest time of an exercise | Drawn "<m:ss>", for example "3:00"; label "Rest time of <exercise name>: <m:ss>" (UXD) |
| Workout, rest running | Rest row | A group "Rest, time left" (UXD) whose value is "<m:ss>", for example "2:41"; not announced by itself |
| Workout, rest running | Buttons of the rest row | Drawn "−15" and "+15", labels "15 seconds less" and "15 seconds more"; two icons with the labels "Restart" and "Skip" (UXD). On the web the last two also show as a tooltip |

<!-- from: ARCH-006 §3.2 "Workout, entering the next set" -->
| Screen | Control | Text |
|---|---|---|
| Workout, entering the next set | Rest row | The same row and buttons |

<!-- from: ARCH-006 §3.2 "Workout, rest over" -->
| Screen | Control | Text |
|---|---|---|
| Workout, rest over | Rest row | "Rest over" (UXD), announced once as an alert; the button "Restart" |

<!-- from: ARCH-006 §3.2 "Workout, rest row out of sight" -->
| Screen | Control | Text |
|---|---|---|
| Workout, rest row out of sight | Bar at the bottom | The same words as the row; while the bar is shown, the row is not in the accessibility tree, so each name is found once |

<!-- from: ARCH-006 §3.2 "Calendar, PRs, Profile, exercise picker: rest over" -->
| Screen | Control | Text |
|---|---|---|
| Calendar, PRs, Profile, exercise picker: rest over | Bar | One button "Rest over" (UXD); announced once as an alert |

<!-- from: ARCH-006 §3.2 "Workout, rest timer off" -->
| Screen | Control | Text |
|---|---|---|
| Workout, rest timer off | Switch | "Rest timer", off; no rest time and no rest row |

<!-- from: ARCH-006 §3.2 "Changing a rest time" -->
| Screen | Control | Text |
|---|---|---|
| Changing a rest time | Row under the exercise's name | "Rest time"; buttons with the labels "15 seconds less" and "15 seconds more" around "<m:ss>"; "Kept for <exercise name> in your next workouts too." (UXD). The row is a group "Rest time of <exercise name>", which tells its buttons apart from those of the rest row |

<!-- from: ARCH-006 §3.2 "Notifications, explanation" -->
| Screen | Control | Text |
|---|---|---|
| Notifications, explanation | Heading, text, button | "Know when your rest is over"; "Fiare can send you a notification when a rest ends while your phone is locked or you use another app. Your phone asks for permission next."; "Continue" (UXD) |

<!-- from: ARCH-006 §3.2 "Workout, notifications refused" -->
| Screen | Control | Text |
|---|---|---|
| Workout, notifications refused | Line and link on the "Rest timer" card | "Notifications are off, so there is no alert while the app is closed."; "Open phone settings" (UXD) |

<!-- from: ARCH-006 §3.2 "Workout, alerts possibly late (Android 12 and later)" -->
| Screen | Control | Text |
|---|---|---|
| Workout, alerts possibly late (Android 12 and later) | Line and link in the same place and look | New ([Q-1](../../artifacts/rest-timer/ARCH-006.md#q-1)): "Your phone may show the alert some minutes late."; "Allow alerts on time" |

<!-- from: ARCH-006 §3.2 "Rest alert" -->
| Screen | Control | Text |
|---|---|---|
| Rest alert | Notification | Title "Rest over", text "<exercise name>" (UXD). Its category in Android's settings is named "Rest timer" |

<!-- from: ARCH-006 §3.2 "Saved workout" -->
| Screen | Control | Text |
|---|---|---|
| Saved workout | Time between sets | "<m:ss> since set <n>", for example "3:20 since set 1"; "<m:ss> since the last set of <exercise name>", for example "3:10 since the last set of Back Squat" (UXD) |

<!-- from: ARCH-006#d-1 -->
### <a id="d-1"></a>D-1: A rest is a record with an end moment, kept by one keeper
- **Decision:** The rest holds: the workout's id, the exercise's id and name, the number of the set it follows, the moment it started, the moment it ends, and its length for the line that shrinks. It has no running counter: every second the screen shows the end moment minus now, rounded up, and the rest is over once that is zero. The rest keeper owns it and writes it to the timer store at every change. That gives [CP-006/US-3.AC-6](../../artifacts/rest-timer/CP-006.md#us-3-ac-6) and [CP-006/US-5.AC-5](../../artifacts/rest-timer/CP-006.md#us-5-ac-5) without anything running in the background.
  - **Start:** the start moment is the set time. A new rest replaces the old one ([CP-006/BR-2](../../artifacts/rest-timer/CP-006.md#br-2)).
  - **"+15" and "−15"** move the end moment and change no rest time. "−15" with 15 seconds or less left skips; "+15" is disabled when more than 10:00 would be left. **"Restart"** starts a rest with the exercise's rest time of now.
  - **Place:** the row stands under the set with that number. When a set above it is removed the number goes down with it; when the exercise is removed, the bar stands in (UXD-006 §5).
  - **End without a flash:** the timer is turned off, the workout is no longer current, the next set is marked as a drop while it is empty, the workout is saved or discarded, the user logs out or deletes the account, or the session ends by itself. The alert is cancelled with it.
  - **Flash:** only when the zero is reached while the app is on screen. A rest that is already over when the app opens is shown as over, without a flash and without a vibration. When the zero is reached while the app is on screen, the rest alert is cancelled at once (a scheduled one and a shown one); the receiver of [D-3](../../artifacts/rest-timer/ARCH-006.md#d-3) and the delegate of [D-4](../../artifacts/rest-timer/ARCH-006.md#d-4) still show nothing while the app is on screen, for an alarm that fires just before the app sees zero.
- **Alternatives:** A counter that is reduced every second (wrong as soon as the phone sleeps or the browser slows down a hidden tab); the rest inside the workout's draft (the draft is removed when it is empty, and the lock-screen view would have to read a whole workout for one time).
- **Consequences:** A change of the phone's clock moves the rest; CP-006 §7 accepts that. A rest found for a workout that the device no longer keeps is dropped.

<!-- from: ARCH-006#d-2 -->
### <a id="d-2"></a>D-2: A set is finished once, and the draft remembers it
- **Decision:** Leaving a field already runs one function on every platform (ARCH-005: focus lost, screen left, app in the background). There, in a current workout, a set that is complete and not yet marked `finished` gets the mark and its set time. If the timer is on, it also starts the rest (FLC-169: the set time no longer depends on the timer). So a set finished with the timer off starts no rest when it is corrected later, and keeps its time ([CP-006/US-1.AC-5](../../artifacts/rest-timer/CP-006.md#us-1-ac-5), [CP-006/US-2.AC-3](../../artifacts/rest-timer/CP-006.md#us-2-ac-3), [CP-006/US-7.AC-3](../../artifacts/rest-timer/CP-006.md#us-7-ac-3)), and Pull-Up's added weight comes after the start ([CP-006/US-2.AC-4](../../artifacts/rest-timer/CP-006.md#us-2-ac-4)). The stored draft's set gets `finished` and `finishedAt`, both optional, so a draft written by an earlier build still opens; its complete sets count as finished. A set that the app adds is new and unmarked.
- **Alternatives:** Work out from the set times alone whether a set is finished (a set from before the timer was turned on would start a rest when it is corrected); start when the next set appears (set 50 has none, and a set can be completed that isn't the last).
- **Consequences:** Clearing a finished set and typing it again starts no second rest; "Restart" does.

<!-- from: ARCH-006#d-3 -->
### <a id="d-3"></a>D-3: Android: an exact alarm with the user's permission, and a late one without
- **Decision:** The alert is set with `setExactAndAllowWhileIdle` for the end moment, at the start of the rest and not when the app is left, so an app that is closed or stopped by the system still alerts. A receiver in the app shows the notification from what the alarm carries, without reading the store or the network. If the app is on screen at that moment, it shows nothing ([CP-006/US-4.AC-1](../../artifacts/rest-timer/CP-006.md#us-4-ac-1)).
  - **Permission:** Android 12 and later count this as "Alarms & reminders" (`SCHEDULE_EXACT_ALARM`). Android 12 and 13 give it at installation; from Android 14 on it is off until the user allows it in the phone's settings. `USE_EXACT_ALARM`, which needs no question, is reserved by Google Play for alarm, timer and calendar apps, and an app that doesn't qualify can't be published.
  - **Without it:** the alarm is set inexact, with `setWindow`; Android may deliver it 10 minutes late or later. The line of §3.2 says so and leads to the settings page. When the user returns with the permission, the line goes and a running rest is set again, exact. The line comes only when notifications are allowed: one line at a time.
  - **Notification:** a category "Rest timer" of high importance with the phone's standard sound and vibration, visible on the lock screen. A tap opens the app on the workout.
- **Alternatives:** A foreground service that keeps the app alive during a rest: it needs no visit to the settings, but shows a second, permanent notification during every rest, which CP-006 §7 leaves to the next roadmap item, and Google Play reviews its use (`specialUse`); the type without a review ends after about 3 minutes, and rests go to 10. `setAlarmClock` (needs the same permission and shows an alarm clock in the status bar at every rest). A push message from a server (against [CP-006/NFR-6](../../artifacts/rest-timer/CP-006.md#nfr-6), and it needs a connection).
- **Consequences:** On Android 14 and later, one visit to the phone's settings, once. Removing the permission later stops the app and cancels the alarm: Android's rule. [CP-006/NFR-1](../../artifacts/rest-timer/CP-006.md#nfr-1) holds with the permission given.

<!-- from: ARCH-006#d-4 -->
### <a id="d-4"></a>D-4: iOS: a local notification; both phones ask at one moment
- **Decision:** iOS gets a `UNTimeIntervalNotificationRequest` with one fixed identifier when the rest starts, with the standard sound and the normal interruption level, so silent mode and focus modes decide. The app's notification delegate is set when the app starts and shows nothing while the app is on screen; a tap reaches it, also when it starts the app.
  - **Asking:** when the timer is turned on, or a current workout is opened with it on, and the state is "not asked", the app shows the explanation and then the phone's question, for sound and alert only. Android before version 13 has no question: the state is "allowed", unless the user turned notifications off. A flag on the device remembers that Android was asked, because Android doesn't say so; "Log out" keeps that flag.
  - **State:** read again at every return to the app, as the user can change it in the settings.
  - **Stale alerts:** opening the app, or the next rest, removes a shown alert ([CP-006/US-5.AC-2](../../artifacts/rest-timer/CP-006.md#us-5-ac-2)).
- **Alternatives:** AlarmKit (iOS 26 and later only, rings through silent mode and focus, which CP-006 rules out); the time-sensitive level (breaks through a focus mode).
- **Consequences:** No entitlement and no change at Apple's developer pages.

<!-- from: ARCH-006#d-5 -->
### <a id="d-5"></a>D-5: Rest settings live with the account; the device sends changes when it can
- **Decision:** The screens always use the device's copy: the last answer of the server with the pending changes over it. A change is written there first and then sent with setRestTimer or setRestTime. While something is pending it is sent again after 5 seconds, then with doubled waits up to 5 minutes, and at once when the app starts, returns to the screen or opens a workout. No error is shown.
  - **The last change wins** (CP-006 §4): each change carries `changedAt`, and the server keeps it only if the one it has is not newer. A phone that was offline for a day can't undo a newer change from the web. A moment in the future counts as the server's now. The answer is always the settings as kept, and replaces the device's copy.
  - **An answer the server gives for good** (404, 422) removes that change from pending; no connection, 5xx or 429 keeps it.
  - **Reading:** getRestSettings runs at the app's start, when a new workout is opened, and on a return to the screen after more than 15 minutes. The screen doesn't wait for it. On a device without a copy the switch is off until the answer comes; an answer never overwrites what the user has just changed.
- **Alternatives:** One operation that replaces all settings (two devices would overwrite each other's exercises); the last request to arrive wins (an old offline change would beat a newer one); the settings in the profile (read at every start and tied to the account's acceptance of the notice).
- **Consequences:** "Log out" clears the copy, with changes that never reached the server. The order depends on the devices' clocks, which is good enough for a rest time.

<!-- from: ARCH-006#d-6 -->
### <a id="d-6"></a>D-6: The predefined rest times stand in the catalogue and come with the settings
- **Decision:** Each exercise of ARCH-006-catalogue.yaml has `rest` in seconds, and the backend's catalogue reader refuses an exercise without one, so a gap fails the build. getRestSettings gives all 60 and the one for custom exercises, 60 seconds. A changed value reaches the apps with their next read, after a deployment of the API and without an app release; own rest times are other data and stay ([CP-006/US-6.AC-7](../../artifacts/rest-timer/CP-006.md#us-6-ac-7)). The app has 60 seconds built in for an id it has no value for, for example a custom exercise just made.
- **Alternatives:** `rest` in the answer of listExercises (every build from before this change would refuse the whole exercise list, as ARCH-005 §13 describes); the list inside the apps (a release for every change, which the PM ruled out); a table edited in the AWS console (a change that no review sees).
- **Consequences:** The list of §5.4 is the PM's to approve.

<!-- from: ARCH-006#d-7 -->
### <a id="d-7"></a>D-7: Set times are part of the set, and one rule decides whether they are kept
- **Decision:** A set gets `finishedAt` in UTC and whole seconds, in the contract and in the stored workout; not in the performance items, so previous performance and PRs never carry it. One function in [COMP-1](../../artifacts/rest-timer/ARCH-006.md#comp-1) decides: if a set time of the workout lies more than 12 hours from its date and time, before or after, all of them are left out ([CP-006/BR-1](../../artifacts/rest-timer/CP-006.md#br-1)). The app applies it when it builds the request, the backend again before it stores. Editing a saved workout sends the times it was opened with; added sets have none ([CP-006/US-7.AC-6](../../artifacts/rest-timer/CP-006.md#us-7-ac-6)).
  - **Shown** in a saved workout, worked out by "times between sets": the set time minus the latest earlier one of the whole workout, without drops, first sets and gaps over 60 minutes. "since set <n>" when that earlier set belongs to the same exercise; else "since the last set of <exercise name>", also between two sets when the user alternates exercises.
- **Alternatives:** Store the rest's length ([CP-006/Q-1](../../artifacts/rest-timer/CP-006.md#q-1) decided against it); refuse such a workout with 422 (the user can't see or repair a set time, so saving must not fail because of one).
- **Consequences:** Without the attribute a set has no time, so old workouts need no migration ([CP-006/NFR-5](../../artifacts/rest-timer/CP-006.md#nfr-5)). The workout keeper's check after an interrupted save compares sets including their times; whole seconds and one rule on both sides keep that exact.

<!-- from: ARCH-006 §5.1 -->
| Entity | Fields | Notes |
|---|---|---|
| Rest | workoutId, exerciseId, exerciseName, afterSet, startedAt, endsAt, length | On the device only ([D-1](../../artifacts/rest-timer/ARCH-006.md#d-1)) |
| Rest timer setting | on, changedAt | With the account; missing means off |
| Own rest time | exerciseId, seconds, changedAt | With the account; one per exercise the user changed |
| Predefined rest time | in the catalogue: `rest` | 180, 120 or 60; custom exercises 60 ([D-6](../../artifacts/rest-timer/ARCH-006.md#d-6)) |
| Set | as in ARCH-005 §5.1, plus finishedAt | The set time ([D-7](../../artifacts/rest-timer/ARCH-006.md#d-7)) |
| Set as typed, in a draft | as in ARCH-005 §3.1, plus finished, finishedAt | On the device only ([D-2](../../artifacts/rest-timer/ARCH-006.md#d-2)) |
| Time between sets | not stored | Worked out when shown ([D-7](../../artifacts/rest-timer/ARCH-006.md#d-7)) |

<!-- from: ARCH-006 §5.2 -->
The table `fitness-<env>`, its keys and its index are unchanged. New items, both under the user's partition, so account deletion removes them with everything else:

| Item | Key | Attributes |
|---|---|---|
| Rest timer setting | `PK` = `USER#<userId>`, `SK` = `REST#TIMER` | `on` (BOOL), `changedAt` (S, sortable UTC) |
| Own rest time | `PK` = `USER#<userId>`, `SK` = `REST#EXERCISE#<exerciseId>` | `seconds` (N), `changedAt` |

Inside the `sets` lists of the workout item a set may have `finishedAt` (S). Nothing is migrated.

<!-- from: ARCH-006 §5.3 -->
| ID | Need | Implementation | Used by |
|---|---|---|---|
| <a id="ap-1"></a>AP-1 | All rest settings of a user | Query, `PK` and `SK` begins with `REST#`, consistent; joined with the bundled catalogue | getRestSettings, and the answer of the two writes |
| <a id="ap-2"></a>AP-2 | Keep a change unless a newer one is kept | A transaction: the profile exists (ARCH-001 §9 "Deleted accounts", else 404); put, on condition that there is no item or its `changedAt` is not newer. A failed second condition is no error | setRestTimer, setRestTime |
| <a id="ap-3"></a>AP-3 | Is the exercise the user's to change | The bundled catalogue, else the custom exercises as in ARCH-001 §5.3 | setRestTime |
| <a id="ap-4"></a>AP-4 | Create, replace and read a workout | The create, replace and read patterns of ARCH-005 §5.3, with the rule of [D-7](../../artifacts/rest-timer/ARCH-006.md#d-7) before storing | createWorkout, updateWorkout, getWorkout |

<!-- from: ARCH-006 §5.4 -->
The same list as in ARCH-006-catalogue.yaml, for the PM's approval ([BRF-006/Q-12](../../artifacts/rest-timer/BRF-006.md#q-12)): 3:00 for the 8 heaviest barbell lifts, 2:00 for the 24 other exercises that work several joints, 1:00 for the 28 that work one joint or the core. A custom exercise has 1:00.

| Rest time | Main muscle group | Exercises |
|---|---|---|
| 3:00 | Chest | Barbell Bench Press, Incline Barbell Bench Press, Decline Barbell Bench Press |
| 3:00 | Back | Deadlift, Rack Pull |
| 3:00 | Legs | Back Squat, Front Squat |
| 3:00 | Shoulders | Overhead Press |
| 2:00 | Chest | Dumbbell Bench Press, Incline Dumbbell Press, Machine Chest Press, Dip, Push-Up |
| 2:00 | Back | Barbell Row, Pendlay Row, Dumbbell Row, T-Bar Row, Seated Cable Row, Lat Pulldown, Pull-Up, Chin-Up |
| 2:00 | Legs | Hack Squat, Goblet Squat, Leg Press, Romanian Deadlift, Bulgarian Split Squat, Walking Lunge, Hip Thrust |
| 2:00 | Shoulders | Seated Dumbbell Shoulder Press, Arnold Press, Machine Shoulder Press |
| 2:00 | Arms | Close-Grip Bench Press |
| 1:00 | Chest | Dumbbell Fly, Cable Crossover, Pec Deck |
| 1:00 | Back | Barbell Shrug |
| 1:00 | Legs | Leg Extension, Lying Leg Curl, Standing Calf Raise |
| 1:00 | Shoulders | Dumbbell Lateral Raise, Cable Lateral Raise, Dumbbell Front Raise, Rear Delt Fly, Face Pull |
| 1:00 | Arms | Barbell Curl, Dumbbell Curl, Hammer Curl, Preacher Curl, Cable Curl, Skull Crusher, Triceps Pushdown, Overhead Triceps Extension, Wrist Curl |
| 1:00 | Core | Cable Crunch, Machine Crunch, Weighted Decline Sit-Up, Weighted Russian Twist, Pallof Press, Cable Woodchopper, Landmine Rotation |

<!-- from: ARCH-006 §7 -->
| Rule | Implemented in | Enforced at |
|---|---|---|
| [CP-006/BR-1](../../artifacts/rest-timer/CP-006.md#br-1) | [COMP-1](../../artifacts/rest-timer/ARCH-006.md#comp-1), [COMP-2](../../artifacts/rest-timer/ARCH-006.md#comp-2), [COMP-3](../../artifacts/rest-timer/ARCH-006.md#comp-3), [COMP-6](../../artifacts/rest-timer/ARCH-006.md#comp-6) | "Is current" when the workout is opened, its date is changed, a set is finished and once a minute while it is open; the rule of [D-7](../../artifacts/rest-timer/ARCH-006.md#d-7) in the app and again in the backend |
| [CP-006/BR-2](../../artifacts/rest-timer/CP-006.md#br-2) | [COMP-1](../../artifacts/rest-timer/ARCH-006.md#comp-1), [COMP-2](../../artifacts/rest-timer/ARCH-006.md#comp-2) | The timer store holds one rest per account; a phone has one alert, which every schedule replaces ([D-3](../../artifacts/rest-timer/ARCH-006.md#d-3), [D-4](../../artifacts/rest-timer/ARCH-006.md#d-4)) |
| [CP-006/BR-3](../../artifacts/rest-timer/CP-006.md#br-3) | [COMP-1](../../artifacts/rest-timer/ARCH-006.md#comp-1), [COMP-6](../../artifacts/rest-timer/ARCH-006.md#comp-6) | The step function in the app; the shared validator in the backend, 422 `VALIDATION_ERROR` on `seconds` |
| [CP-006/BR-4](../../artifacts/rest-timer/CP-006.md#br-4) | [COMP-1](../../artifacts/rest-timer/ARCH-006.md#comp-1), [COMP-6](../../artifacts/rest-timer/ARCH-006.md#comp-6) | One function chooses the rest time (§3.1); own and predefined ones are kept apart ([D-6](../../artifacts/rest-timer/ARCH-006.md#d-6)) |
| [CP-006/BR-5](../../artifacts/rest-timer/CP-006.md#br-5) | [COMP-1](../../artifacts/rest-timer/ARCH-006.md#comp-1) | "Times between sets" ([D-7](../../artifacts/rest-timer/ARCH-006.md#d-7)) |

<!-- from: ARCH-006 §8 "[CP-006/NFR-1](CP-006.md#nfr-1)" -->
| Requirement | How it is met | Verification |
|---|---|---|
| [CP-006/NFR-1](../../artifacts/rest-timer/CP-006.md#nfr-1) | The phone's own exact alarm and local notification ([D-3](../../artifacts/rest-timer/ARCH-006.md#d-3), [D-4](../../artifacts/rest-timer/ARCH-006.md#d-4)) | By hand, 10 rests of 60 seconds on an Android phone and on an iPhone, locked, permissions given, filmed next to a clock |

<!-- from: ARCH-006 §8 "[CP-006/NFR-2](CP-006.md#nfr-2)" -->
| Requirement | How it is met | Verification |
|---|---|---|
| [CP-006/NFR-2](../../artifacts/rest-timer/CP-006.md#nfr-2) | The rest starts without a tap, and the row never takes the cursor or scrolls the screen | Timed by hand at acceptance, the rests left out |

<!-- from: ARCH-006 §8 "[CP-006/NFR-5](CP-006.md#nfr-5)" -->
| Requirement | How it is met | Verification |
|---|---|---|
| [CP-006/NFR-5](../../artifacts/rest-timer/CP-006.md#nfr-5) | No migration; a missing `finishedAt` means none ([D-7](../../artifacts/rest-timer/ARCH-006.md#d-7)) | An integration test that writes items in the old form, taken from today's code, and reads them through the API |
