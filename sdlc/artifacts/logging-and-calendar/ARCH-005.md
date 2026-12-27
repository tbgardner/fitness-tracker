---
id: ARCH-005
type: architecture
title: "Fiare — quicker workout logging and a clearer calendar"
version: 2
status: approved
parents:
  - id: CP-005
    version: 2
contracts:
  - ARCH-005.openapi.yaml
data_files:
  - ARCH-005-catalogue.yaml
ui_components: [COMP-2, COMP-3]
owner: "Tiberiu (tech lead)"
drafted_by: "AI (Claude, project thread)"
created: 2026-12-25
updated: 2026-12-26
approved_by: "AI gate (gate-reviewer@3, claude-opus-5-5)"
approved_at: 2026-12-26
---

# Fiare — quicker workout logging and a clearer calendar — Architecture

## 1. Summary
Most of this change is in the apps. What a user enters is kept in a small store on the device, one per account, and one object in the apps, the workout keeper, owns that store and the save that runs behind the calendar. The client makes the workout's id before the first save, so a repeated save replaces the same workout instead of adding a second one. The API gets three optional properties: the workout's id, `drop` on a set and `bodyweight` on an exercise. Weighted Pull-Up, Weighted Chin-Up and Weighted Dip keep their ids and get a new name, so the logged history belongs to the new exercises without a migration. No new AWS resource; the running cost stays the same.

## 2. Inputs and constraints
- Change proposal: CP-005 v2 (parent Brief BRF-005 v2). Brief constraints carried forward: online-only product (only the unfinished workout is kept on the device), AWS cost ≤ $10 / month in total, tests add no cost (including Cognito's monthly active users), stored workouts keep their content, hands-off run after BRF-004's agent tasks are finished.
- **A delta on ARCH-001, ARCH-002 and ARCH-004.** Components keep their IDs; there is no new one. Where this Architecture differs from them on the same item, ARCH-005 wins once approved: createWorkout without an id from the client, the sets of a selected day, which only the wide day panel showed (ARCH-002 §3.2), the empty month's and the day panel's own "Log workout" buttons (ARCH-002 §3.2), and the catalogue (ARCH-001-catalogue.yaml).
- The screens look as UXD-005 says; it is drafted alongside. Where its answer to Q-1 changes the wide workout screen, [D-9](#d-9) follows it.
- Constitution CON v3 applies without an exception. P-4: every new rule is written once, in [COMP-1](#comp-1). P-17: nothing derived is stored.
- Usage assumptions: ARCH-001 §2 (100 users, about 3 workouts a week each).

## 3. Components
| ID | Component | Responsibility | Technology |
|---|---|---|---|
| <a id="comp-1"></a>COMP-1 | Shared module | The rules: weight per exercise kind, empty sets, drops after a removal, the PR order, the text of a set ([D-2](#d-2), [D-3](#d-3), [D-4](#d-4)); the draft store and its model ([D-5](#d-5)); the API client's new properties and its time limit ([D-6](#d-6)) | Kotlin Multiplatform |
| <a id="comp-2"></a>COMP-2 | Mobile app | The workout keeper ([D-6](#d-6)), the changed screens of UXD-005, the muscle picture ([D-8](#d-8)); app-private storage on Android and iOS | Compose Multiplatform |
| <a id="comp-3"></a>COMP-3 | Web app | The same screens, the wide workout screen ([D-9](#d-9)); browser storage | Compose Multiplatform for Web (Wasm) |
| <a id="comp-6"></a>COMP-6 | API service (backend module) | createWorkout with the client's id ([D-1](#d-1)); the new set and exercise properties; packages `workout` and `exercise` | Kotlin/JVM 21 on Lambda |
| <a id="comp-7"></a>COMP-7 | Database | No change to the table or its index; `drop` is a new attribute inside the stored sets (§5.2) | DynamoDB |
| <a id="comp-11"></a>COMP-11 | Delivery | The contract copies in `contracts/` (`openapi.yaml`, `catalogue.yaml`, `theme.yaml`) and the theme generator's `muscle_picture` block | GitHub Actions, Python |

### 3.1 Public interfaces between components
**Draft store in [COMP-1](#comp-1)** (`shared/draft`):

| Operation | Input | Result |
|---|---|---|
| read | user id | the kept drafts of that user: at most one *new* and one *edit* draft |
| write | user id, draft | replaces the draft of the same kind |
| remove | user id, kind | that draft is gone |
| clear | user id | nothing of that user is left on the device |

A draft holds: `format` (1), the kind, the workout's id, date and time as typed with the moment it was opened, the exercises (id, name, muscle groups, `bodyweight`, so that it opens without a connection), every set as typed with its drop mark, for an edit draft the saved workout it started from, and the state: `editing`, `saving` or `notSaved` with the error code, if the server gave one. `SecureTokenStorage` stays for tokens only. Tests use `InMemoryDraftStore`.

**Workout keeper in [COMP-2](#comp-2)** (`app/workouts`, common code, so [COMP-3](#comp-3) uses it too): created per signed-in session above the screens. It publishes the two drafts with their states; the screens change drafts only through it.

**API client:** createWorkout, updateWorkout and getWorkout have a time limit of 15 seconds ([Q-2](#q-2)).

### 3.2 Screen texts
Only the rows this change adds or changes; every other word of ARCH-001, ARCH-002 and ARCH-004 §3.2 stays. Texts marked (UXD) come from UXD-005 §5. As before, a text the theme draws in upper case keeps these words in the accessibility tree.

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
| Calendar, wide layout | Day panel | The day as its heading, "<day> <Month>", for example "25 December"; for a day without a workout "No workouts on this day" (UXD) |
| Log workout | Heading of an edit draft | "This workout has unsaved changes." (UXD) |
| Log workout | Message after a failed save (string resource `workout_error_not_saved`) | A line above the date that says the workout was not saved; for `FUTURE_DATE` the existing message about the date instead |
| Log workout | Buttons | "Add set" (accessibility label "Add set to <exercise name>", unchanged), "Add exercise", "Discard workout" for a new workout, "Discard changes" for a saved one with unsaved changes (UXD) |
| Log workout | Column headings | "Previous", "Reps", "kg", or "+ kg" for a bodyweight exercise; hidden from the accessibility tree as before |
| Log workout | Fields of a set | "<exercise name> set <n> reps", "<exercise name> set <n> weight (kg)", and for a bodyweight exercise "<exercise name> set <n> added weight (kg)"; accessibility labels, not drawn |
| Log workout | Drop button, from set 2 on | Drawn "Drop"; accessibility label "<exercise name> set <n> is a drop of set <n - 1>", with an on/off state |
| Log workout | Previous performance | The text of a set as on the calendar; its label "Previous performance set <n>" is unchanged |
| Discard workout | Confirmation | Heading "Discard this workout?", buttons "Discard workout", "Cancel"; the line under the heading as in UXD-005 §5 |
| Discard changes | Confirmation | Heading "Discard your changes?", buttons "Discard changes", "Cancel" |
| Other unsaved changes | Question | Heading "Save your other changes first?", a line that names the other workout's day, for example "You have unsaved changes in your workout of 8 December.", buttons "Save changes", "Discard changes", "Cancel" |
| Log out | Confirmation | Heading "Log out and discard your workout?", buttons "Log out and discard", "Cancel" |
| Exercise picker | Card | The name, then the muscle groups, "<Main>, <secondary>", for example "Back, arms"; for a custom exercise followed by " · Custom" (UXD). The muscle picture has no label |
| Exercise picker | Details button | An icon with the accessibility label "Details of <exercise name>" (unchanged) |
| Workout, wide layout | Exercise list | Heading "Add exercise" above the picker's own controls |
| PRs | Row of a PR without weight | "<reps> reps" and the date, for example "12 reps" and "11 December 2026", without a score |

## 4. Decisions

### <a id="d-1"></a>D-1: The client makes the workout's id, and a repeated create replaces
- **Decision:** When a new workout is first entered, the app makes a random UUID for it, keeps it in the draft and sends it as `id` with createWorkout. The backend puts the workout item with the condition that the key doesn't exist. If it does, the stored workout is the caller's own from an earlier try, as the key holds the user id: the backend replaces it through the same path as updateWorkout and answers 201 with the stored workout ([CP-005/BR-6](CP-005.md#br-6), [CP-005/US-3.AC-5](CP-005.md#us-3-ac-5)). An `id` that is no UUID answers 422; a request without one works as today.
- **Alternatives:** An idempotency key with stored answers (another item to keep and expire, and it repeats the old answer when the user has changed the workout since); PUT that creates (updateWorkout would no longer answer 404 for a deleted workout); let the client look for a similar workout before a retry (a guess).
- **Consequences:** The newest content wins, also when the user corrected a set between two tries. One extra read, only on a repeat. Ids of other users are never seen: the same UUID in another account is another key.

### <a id="d-2"></a>D-2: A drop is a mark on a set
- **Decision:** A set gets `drop`, left out when false, in the contract, in the stored sets of the workout item and of the performance item. The position rule is written once in [COMP-1](#comp-1): after empty sets are left out or a set is removed, the first set's mark is taken off and every other mark stays. That gives [CP-005/US-5.AC-5](CP-005.md#us-5-ac-5) and [CP-005/US-5.AC-6](CP-005.md#us-5-ac-6) without storing which set a drop belongs to. The backend refuses a mark on a first set with 422 on that field.
- **Alternatives:** Nested drops inside a set (a drop is a set of its own with a number and a PR, [CP-005/BR-5](CP-005.md#br-5), and every reader would have to flatten them); a group id per drop set (more to keep consistent on every removal).
- **Consequences:** Stored sets without the attribute read as no drop, so old workouts need no migration ([CP-005/NFR-3](CP-005.md#nfr-3)). An app build from before this change refuses properties it doesn't know: it can't show a workout with a drop, nor the exercise list, which now has `bodyweight` (§13).

### <a id="d-3"></a>D-3: Bodyweight exercises are the old ids under new names
- **Decision:** ARCH-005-catalogue.yaml renames `weighted-pull-up`, `weighted-chin-up` and `weighted-dip` to Pull-Up, Chin-Up and Dip, adds `push-up`, and marks the four with `bodyweight: true`. Names are read from the catalogue at every request, so earlier sets, their previous performance and PRs belong to the new names at once ([CP-005/US-4.AC-5](CP-005.md#us-4-ac-5)). `weightKg` holds the added weight. The shared validators take the exercise's kind: weight 0 is valid only for a bodyweight exercise ([CP-005/BR-2](CP-005.md#br-2)). The backend reads the kind from its bundled catalogue, never from the request; a custom exercise is never one.
- **Alternatives:** New ids and a migration of stored sets (a rewrite of users' data for a name); an alias table (a second place to look up on every read); a separate `addedWeightKg` (two weight fields, and every score and screen would choose between them).
- **Consequences:** The id says "weighted" for good; it is never shown. A custom exercise with one of the four names from before stays as it is and is told apart by "Custom" ([CP-005/US-4.AC-11](CP-005.md#us-4-ac-11)); the check for new custom names uses the catalogue's names, so it refuses the four from the same deployment on.

### <a id="d-4"></a>D-4: One place for the text of a set and for the PR order
- **Decision:** [COMP-1](#comp-1) gets the function that writes a set as "5 × 105" or "8 reps", used by the calendar, previous performance and the PR list, and the PR order of [CP-005/BR-4](CP-005.md#br-4): highest score, then, only when the score is 0, most reps, then earliest instant, then lowest set number. Drops take part like any set.
- **Alternatives:** Each screen writes its own text (three places to differ); a score that counts body weight (not asked for, and the weight isn't known).
- **Consequences:** The PR order changes nothing for sets with a weight.

### <a id="d-5"></a>D-5: Drafts are kept in app-private storage, per account
- **Decision:** One JSON document per user id. Android: a file in the app's no-backup folder. iOS: a file in Application Support with complete-until-first-unlock protection, left out of backups. Web: `localStorage` under `fiare.drafts.<user id>`, because session storage ends with the tab, which [CP-005/US-1.AC-1](CP-005.md#us-1-ac-1) forbids. A change is written at most 250 ms after it was made, and at once when a field or the screen is left or the app goes to the background. A draft that equals its start (a new workout without exercises and with an unchanged date, an edit equal to the saved workout) is removed, so nothing is kept for a workout that was only looked at ([CP-005/US-1.AC-3](CP-005.md#us-1-ac-3)). "Log out" and account deletion call clear for that user; a session that ends by itself does not ([CP-005/US-1.AC-7](CP-005.md#us-1-ac-7)).
- **Alternatives:** Keep drafts on the server (sends an unsaved workout, against [CP-005/NFR-4](CP-005.md#nfr-4), and needs a connection); a client database such as SQLDelight or IndexedDB (a dependency for one small document); the tokens' secure storage (made for small secrets, and on the web it ends with the tab).
- **Consequences:** No new dependency. On the web, someone with the same browser profile could read the document with developer tools, as with any site data; the app never shows it to another account. After a browser tab is closed the user logs in again, as today, and then finds the workout. A document with an unknown `format` or that can't be read is ignored and removed, never a crash.

### <a id="d-6"></a>D-6: One keeper owns the drafts and the one running save
- **Decision:** The workout keeper lives above the screens, so leaving a screen never cancels a save. "Save workout" runs the shared validators; if they pass, the state becomes `saving`, the draft is written, the calendar is shown on the workout's month with its day selected, and only then the request starts, so [CP-005/NFR-2](CP-005.md#nfr-2) doesn't depend on the network.
  - **Success:** the draft is removed and the workout in the answer is shown on its day without another request; the month is loaded again behind it.
  - **Failure:** any other answer, no connection, or 15 seconds without an answer: `notSaved`, with the error code if there is one. "Try again" sends the same draft with the same id.
  - **Start:** a draft found in `saving` belongs to a save whose end is unknown. The keeper calls getWorkout with its id: the same content means saved, and the draft is removed; anything else, also no answer, means `notSaved` ([CP-005/US-3.AC-6](CP-005.md#us-3-ac-6)).
  - **After a lost answer** the server's list can hold the workout of a `notSaved` new draft. The calendar shows it once, as "Not saved", by the id they share.
  - **One save at a time.** While it runs, "Log workout" is disabled ([CP-005/US-3.AC-7](CP-005.md#us-3-ac-7)) and an opened saved workout can be read but not changed ([Q-1](#q-1)).
  - **A second saved workout:** the first change in it is held back while another edit draft exists, and the question of [CP-005/US-1.AC-10](CP-005.md#us-1-ac-10) is shown. "Save changes" saves the other draft and then lets the change through; if that save fails, the question stays with the error.
- **Alternatives:** The operating system's background jobs (WorkManager, background URL sessions: two platform libraries and none for the web, for a save that takes a second); a queue of several unsaved workouts (the Change proposal allows one of each kind).
- **Consequences:** If the app is closed during a save, the request may or may not arrive; the check at the start tells which. No retry runs by itself: the user chooses "Try again", as [CP-005/US-3.AC-4](CP-005.md#us-3-ac-4) says.

### <a id="d-7"></a>D-7: A day's sets are read when the day is selected
- **Decision:** On every layout the selected day loads each of its workouts with getWorkout, as the wide day panel does today, and keeps them in memory for the session until a save or a deletion changes them. If one fails, its row keeps the exercise names from listWorkouts, shows the error and still opens ([CP-005/US-7.AC-2](CP-005.md#us-7-ac-2)).
- **Alternatives:** Put all sets into listWorkouts (up to 62 days of sets for one selected day, against the response time of [CP-001/NFR-1](../../archive/fitness-tracker/CP-001.md#nfr-1)); a new operation per day (a contract change that saves at most a request or two).
- **Consequences:** One small request per workout of the selected day; no contract change.

### <a id="d-8"></a>D-8: The muscle picture is drawn from shapes
- **Decision:** One composable draws front and back from a fixed set of simple shapes, each belonging to a muscle group or to none, with the colours of the theme: the main group at full strength, the secondary one at the theme's `secondary_opacity`, the rest in `neutral`. It is hidden from the accessibility tree; the card's text carries the groups ([CP-005/US-6.AC-4](CP-005.md#us-6-ac-4)). The shapes are those of the mockups in UXD-005.
- **Alternatives:** One image per exercise (60 images, none for custom exercises); one image per pair of groups (36 images); a third-party anatomy picture set (a licence and a download size).
- **Consequences:** Custom exercises get a picture without extra work ([CP-005/US-6.AC-2](CP-005.md#us-6-ac-2)). The six groups are coarse: "arms" is the whole arm.

### <a id="d-9"></a>D-9: The wide workout screen reuses the phone's parts
- **Decision:** In `LayoutMode.Wide` ([ARCH-002/D-4](../../archive/visual-refresh/ARCH-002.md#d-4): 1024 px or more, web only) the exercise cards go into two columns, left to right, then down, and the exercise picker is shown as a column of 304 px at the right, with its own scrolling, instead of over the screen. The content is at most 1200 px wide. The draft lives in the keeper, not in the layout, so a change of the window's width only draws the same draft again ([CP-005/US-9.AC-3](CP-005.md#us-9-ac-3)). On Calendar the month is 560 px wide and the day panel takes the rest.
- **Alternatives:** Two wide columns with the picker over the screen (UXD-005 Q-1, option 2: the same parts, only the placement differs); a table like a spreadsheet for desktop (a second workout screen to keep in step).
- **Consequences:** One workout screen with two placements. Keyboard order follows the columns' order: card by card.

## 5. Data model

### 5.1 Entities
| Entity | Fields | Notes |
|---|---|---|
| Set | reps, weightKg, drop | `weightKg` ≥ 0; 0 only for a bodyweight exercise, where it is the added weight ([D-3](#d-3)). `drop` is new ([D-2](#d-2)) |
| Drop set | not stored | A set and the marked sets directly after it, worked out when shown |
| Exercise | as in ARCH-001 §5.1, plus bodyweight | From the catalogue only |
| Unfinished workout, unsaved changes, "Not saved" | the draft of §3.1 | On the device only ([D-5](#d-5)) |
| Empty set | not stored | Left out before the request is built ([CP-005/BR-3](CP-005.md#br-3)) |
| Muscle picture | not stored | Drawn ([D-8](#d-8)) |
| Workout, WorkoutExercise, PerformanceItem | as in ARCH-001 §5.1 | Their sets carry `drop`; the workout's id comes from the client ([D-1](#d-1)) |

### 5.2 Storage design
The table `fitness-<env>`, its keys and its index are unchanged. Inside the `sets` lists of the workout and performance items a set may have the attribute `drop` (BOOL), written only when true. Nothing is migrated: items without it read as before ([CP-005/NFR-3](CP-005.md#nfr-3)). On the device: one JSON document per user ([D-5](#d-5)).

### 5.3 Access patterns
| ID | Need | Implementation | Used by |
|---|---|---|---|
| <a id="ap-1"></a>AP-1 | Create a workout once per id | ARCH-001 AP-3 with the condition "must not exist" on the workout item; if it exists, ARCH-001 AP-2 and then the replacement of AP-3 | createWorkout ([D-1](#d-1)) |
| <a id="ap-2"></a>AP-2 | Replace a workout | ARCH-001 AP-3, unchanged | updateWorkout |
| <a id="ap-3"></a>AP-3 | One workout with its sets | ARCH-001 AP-2, unchanged | getWorkout |
| <a id="ap-4"></a>AP-4 | PR per exercise | ARCH-001 AP-5, with the order of [D-4](#d-4) | listPersonalRecords |
| <a id="ap-5"></a>AP-5 | Previous performance | ARCH-001 AP-4, unchanged | getPreviousPerformance |
| <a id="ap-6"></a>AP-6 | Exercises | The bundled catalogue plus ARCH-001 AP-6 | listExercises |

## 6. API contract
Full contract in `ARCH-005.openapi.yaml`, a delta on the product's contract with ARCH-004's merged over it. listWorkouts, createExercise, deleteWorkout and the profile operations keep their definitions. All additions are optional properties.

| Operation | Method and path | Main stories |
|---|---|---|
| listExercises | `GET /exercises` | [CP-005/US-4](CP-005.md#us-4) |
| getPreviousPerformance | `GET /exercises/{exerciseId}/previous-performance` | [CP-005/US-4](CP-005.md#us-4) |
| createWorkout | `POST /workouts` | [CP-005/US-2](CP-005.md#us-2), [CP-005/US-3](CP-005.md#us-3), [CP-005/US-4](CP-005.md#us-4), [CP-005/US-5](CP-005.md#us-5) |
| getWorkout | `GET /workouts/{workoutId}` | [CP-005/US-3](CP-005.md#us-3), [CP-005/US-7](CP-005.md#us-7) |
| updateWorkout | `PUT /workouts/{workoutId}` | [CP-005/US-2](CP-005.md#us-2), [CP-005/US-3](CP-005.md#us-3), [CP-005/US-5](CP-005.md#us-5) |
| listPersonalRecords | `GET /personal-records` | [CP-005/US-4](CP-005.md#us-4), [CP-005/US-5](CP-005.md#us-5) |

## 7. Business rule enforcement
| Rule | Implemented in | Enforced at |
|---|---|---|
| [CP-005/BR-1](CP-005.md#br-1) | [COMP-1](#comp-1), [COMP-2](#comp-2), [COMP-3](#comp-3) | The draft store holds at most one draft of each kind per user ([D-5](#d-5)); the keeper asks before a second edit draft ([D-6](#d-6)). Dots, PRs and previous performance come from the server, which has no drafts |
| [CP-005/BR-2](CP-005.md#br-2) | [COMP-1](#comp-1), [COMP-6](#comp-6) | The set validator with the exercise's kind ([D-3](#d-3)), in the fields and again in the backend, which decides |
| [CP-005/BR-3](CP-005.md#br-3) | [COMP-1](#comp-1) | The function that builds the request from a draft; the backend never gets an empty set and refuses one as an invalid set |
| [CP-005/BR-4](CP-005.md#br-4) | [COMP-1](#comp-1), [COMP-6](#comp-6) | The PR order ([D-4](#d-4)), computed on read |
| [CP-005/BR-5](CP-005.md#br-5) | [COMP-1](#comp-1), [COMP-6](#comp-6) | The drop rule ([D-2](#d-2)); the limit of 50 sets counts drops because they are sets |
| [CP-005/BR-6](CP-005.md#br-6) | [COMP-2](#comp-2), [COMP-3](#comp-3), [COMP-6](#comp-6) | The id in the draft and the condition in the transaction ([D-1](#d-1)) |
| [CP-001/BR-7](../../archive/fitness-tracker/CP-001.md#br-7), [CP-001/BR-11](../../archive/fitness-tracker/CP-001.md#br-11), which CP-005 cites and `check_architecture.py` reads as `CP-005/BR-7` and `CP-005/BR-11` | [COMP-1](#comp-1), [COMP-6](#comp-6) | Unchanged validators, run after empty sets are left out |

## 8. Non-functional requirements
| Requirement | How it is met | Verification |
|---|---|---|
| [CP-005/NFR-1](CP-005.md#nfr-1) | The next set appears by itself; the calendar comes back at once | Timed by hand on a phone, before the first task and at acceptance |
| [CP-005/NFR-2](CP-005.md#nfr-2) | The calendar is shown before the request starts ([D-6](#d-6)) | A ui test whose API never answers |
| [CP-005/NFR-3](CP-005.md#nfr-3) | No migration; missing attributes have a fixed meaning (§5.2) | An integration test that writes items in the old form, taken from today's code, and reads them through the API |
| [CP-005/NFR-4](CP-005.md#nfr-4) | Drafts only in app-private storage, cleared by "Log out" and account deletion ([D-5](#d-5)) | ui tests that count requests before "Save workout" and read the store after both; a test with two users on one store |
| [CP-005/NFR-5](CP-005.md#nfr-5) | Words or a shape next to every colour (§3.2); controls of at least 48 dp as in UXD-005 §7 | The accessibility scan in every ui run; a screen-reader pass before release. This also keeps [CP-001/NFR-7](../../archive/fitness-tracker/CP-001.md#nfr-7), which `check_architecture.py` reads as `CP-005/NFR-7` |
| [CP-005/NFR-6](CP-005.md#nfr-6) | No new AWS resource; the tests use the fixed accounts that exist (§11.2) | §11; the monthly cost review |

## 9. Security
- **Who can see what.** createWorkout with an id touches only keys under the caller's user id ([D-1](#d-1)). The isolation tests get one more case: user B creates a workout with the id of user A's, and A's is unchanged.
- **On the device.** A draft holds training data, a user id and no email or token. It is app-private on phones and left out of backups; the limit on the web is in [D-5](#d-5).
- **Logs.** Neither the apps nor the backend log a draft's content (CON/P-6).
- **Input.** The backend checks everything again: weights by the catalogue's kind, drop marks, the id's form.

## 10. Environments and delivery
| Environment | Purpose | Deploys |
|---|---|---|
| dev | Integration and end-to-end tests | The API function first, then the web app, in the existing deploy run |
| prod | Users | The same run after the tech lead's approval, started by the PM |

The backend works with the apps of before and after, except as §13 says. No setup by a human, no secret, no console step. Coding starts after BRF-004's agent tasks, on a main branch that has ARCH-004's contract in `contracts/`.

## 11. Cost estimate
### 11.1 Running cost
| Service | Assumption | Estimate / month |
|---|---|---|
| Lambda, API Gateway | One getWorkout per workout of a selected day also on phones: about 100 users × 60 selections | ≈ $0.01 |
| DynamoDB | The same reads, and one more read for a repeated save | ≈ $0.01 |
| **Added** | | **≈ $0.02**; the product stays at the ≈ $6.70–7.65 of ARCH-004 §11, within $10 |

### 11.2 Paid services in development and tests
| Service | Used by | Billed unit, free allowance | Estimate per run / month | Guard |
|---|---|---|---|---|
| Cognito (dev), password users | Integration and end-to-end runs, with the fixed accounts that exist | Monthly active user, 10,000 free on Lite | $0 | No case needs a new sign-up. The case that deletes an account proves the device's part with a faked API at ui level |
| Lambda, API Gateway, DynamoDB (dev) | The same runs | Requests, mostly inside the free allowance | < $0.01 | None needed |

## 12. Acceptance criteria covered outside the API
| Acceptance criteria | Covered by |
|---|---|
| [CP-005/US-1.AC-1](CP-005.md#us-1-ac-1), [CP-005/US-1.AC-2](CP-005.md#us-1-ac-2), [CP-005/US-1.AC-3](CP-005.md#us-1-ac-3), [CP-005/US-1.AC-4](CP-005.md#us-1-ac-4), [CP-005/US-1.AC-5](CP-005.md#us-1-ac-5), [CP-005/US-1.AC-6](CP-005.md#us-1-ac-6), [CP-005/US-1.AC-7](CP-005.md#us-1-ac-7), [CP-005/US-1.AC-8](CP-005.md#us-1-ac-8), [CP-005/US-1.AC-9](CP-005.md#us-1-ac-9), [CP-005/US-1.AC-10](CP-005.md#us-1-ac-10) | [COMP-1](#comp-1): the draft store ([D-5](#d-5)); [COMP-2](#comp-2), [COMP-3](#comp-3): the keeper ([D-6](#d-6)) and the confirmations |
| [CP-005/US-2.AC-1](CP-005.md#us-2-ac-1), [CP-005/US-2.AC-2](CP-005.md#us-2-ac-2), [CP-005/US-2.AC-3](CP-005.md#us-2-ac-3), [CP-005/US-2.AC-4](CP-005.md#us-2-ac-4), [CP-005/US-2.AC-5](CP-005.md#us-2-ac-5), [CP-005/US-2.AC-8](CP-005.md#us-2-ac-8), [CP-005/US-2.AC-9](CP-005.md#us-2-ac-9) | [COMP-1](#comp-1): whether the last set is complete and whether the exercise is full; [COMP-2](#comp-2), [COMP-3](#comp-3): the row is added when a field is left |
| [CP-005/US-3.AC-1](CP-005.md#us-3-ac-1), [CP-005/US-3.AC-3](CP-005.md#us-3-ac-3), [CP-005/US-3.AC-7](CP-005.md#us-3-ac-7), [CP-005/US-3.AC-8](CP-005.md#us-3-ac-8), [CP-005/US-3.AC-9](CP-005.md#us-3-ac-9) | [COMP-2](#comp-2), [COMP-3](#comp-3): the keeper's states on the calendar ([D-6](#d-6)) |
| [CP-005/US-4.AC-4](CP-005.md#us-4-ac-4) | [COMP-1](#comp-1): the text of a set ([D-4](#d-4)) |
| [CP-005/US-5.AC-1](CP-005.md#us-5-ac-1), [CP-005/US-5.AC-4](CP-005.md#us-5-ac-4) | [COMP-2](#comp-2), [COMP-3](#comp-3): the drop button from set 2 on; [COMP-1](#comp-1): the rule ([D-2](#d-2)) |
| [CP-005/US-6.AC-1](CP-005.md#us-6-ac-1), [CP-005/US-6.AC-2](CP-005.md#us-6-ac-2), [CP-005/US-6.AC-3](CP-005.md#us-6-ac-3), [CP-005/US-6.AC-4](CP-005.md#us-6-ac-4) | [COMP-2](#comp-2), [COMP-3](#comp-3): the cards and the picture ([D-8](#d-8)); the existing filter |
| [CP-005/US-7.AC-2](CP-005.md#us-7-ac-2) | [COMP-2](#comp-2), [COMP-3](#comp-3): the row without its sets ([D-7](#d-7)) |
| [CP-005/US-8.AC-1](CP-005.md#us-8-ac-1), [CP-005/US-8.AC-2](CP-005.md#us-8-ac-2), [CP-005/US-8.AC-3](CP-005.md#us-8-ac-3), [CP-005/US-8.AC-4](CP-005.md#us-8-ac-4), [CP-005/US-8.AC-5](CP-005.md#us-8-ac-5) | [COMP-2](#comp-2), [COMP-3](#comp-3): the header, the empty texts and the one button (§3.2) |
| [CP-005/US-9.AC-1](CP-005.md#us-9-ac-1), [CP-005/US-9.AC-2](CP-005.md#us-9-ac-2), [CP-005/US-9.AC-3](CP-005.md#us-9-ac-3) | [COMP-3](#comp-3): the wide layout ([D-9](#d-9)) |
| [CP-002/US-6.AC-5](../../archive/visual-refresh/CP-002.md#us-6-ac-5), [CP-002/US-6.AC-6](../../archive/visual-refresh/CP-002.md#us-6-ac-6), which CP-005 cites and `check_architecture.py` reads as `CP-005/US-6.AC-5` and `CP-005/US-6.AC-6` | [COMP-3](#comp-3): the first is kept (the day panel scrolls), the second is superseded by [CP-005/US-8.AC-4](CP-005.md#us-8-ac-4) |

## 13. Risks
| Risk | Impact | Mitigation |
|---|---|---|
| App builds from before this change refuse unknown properties: the exercise list has `bodyweight` for them from the first deployment on | The exercise picker of the old test builds (Play internal testing, TestFlight) stops working, and a web tab left open until it is reloaded | No public release exists; new test builds are made after the prod deployment. If a public release comes first, this needs a new answer |
| A save arrives at the server after the user's next try, delayed on the network by more than the time limit | The older content could replace the newer | The API function stops after 10 seconds and the client waits 15, so only a request held up on its way can do this; the user sees the stored sets on the calendar |
| The user logs out while a save runs | The save may still reach the server although the user confirmed that it is discarded | The keeper cancels the request; one already at the server stays saved and is on the calendar at the next login |
| `localStorage` is full or switched off (private windows of some browsers) | The workout isn't kept on the web | The draft stays in memory, so logging and saving work as today; writing fails without a message, and a ui test covers it |
| BRF-004 changes the same files (`SignedInShell`, the profile screen, the contract copies) | Conflicts | Coding starts after its agent tasks; the Plan reads the code as it is then |
| The keeper touches most signed-in screens | Existing ui tests of the calendar and the workout screen change in many places | The Plan moves the screens one by one behind the keeper, each with its tests |

## 14. Open questions
| ID | Question | Raised by | Affects | Status | Answer |
|---|---|---|---|---|---|
| <a id="q-1"></a>Q-1 | While a save runs, at most 15 seconds, can the user change another saved workout? The Change proposal only says that "Log workout" is disabled. (1) No: it opens, but its fields are disabled until the save has ended. (2) Yes: then a save that fails can leave two sets of unsaved changes, and the app has to ask which to keep. Recommendation: (1), it is seldom noticed and keeps the rule of one draft of each kind. | Architecture agent | [D-6](#d-6), [CP-005/BR-1](CP-005.md#br-1) | answered | (1): it opens, but can't be changed until the save has ended (Tiberiu Gradinariu, 2026-12-25) |
| <a id="q-2"></a>Q-2 | After how long without an answer is a save "Not saved"? (1) 15 seconds: longer than the API's own limit of 10, so a slow save is not called failed. (2) 30 seconds: more patient on a bad connection, but the button stays disabled longer. Recommendation: (1). | Architecture agent | [D-6](#d-6), [CP-005/US-3.AC-3](CP-005.md#us-3-ac-3) | answered | (1): 15 seconds (Tiberiu Gradinariu, 2026-12-25) |

## 15. Approval checklist
- [x] Decisions accepted (tech lead)
- [x] Every Change proposal acceptance criterion covered (§6 operations + §12)
- [x] §3.2 Screen texts complete: every screen the stories need, every control a user sees or a test finds (UI products)
- [x] Every business rule and NFR has an implementation and verification (§7, §8)
- [x] Cost estimate within the Change proposal's cost NFR
- [x] §11.2 lists every paid service development and tests use, with its estimate and guard (PM approves the spend)
- [x] Data files approved by their owner (e.g. PM for product content)
- [x] No open questions remain

## Changelog
| Version | Date | Author | Change |
|---|---|---|---|
| 1 | 2026-12-25 | AI (Claude, project thread) | Initial draft from CP-005 v1 |
| 2 | 2026-12-26 | AI (Claude, project thread) | Parent CP-005 v1 → v2; §3.2, PR row without weight: example "11 December 2026" (Q-TASK-20-2). Decisions, components, API and data unchanged; v1 was approved on 2026-12-25 by Tiberiu Gradinariu (tech lead) |
