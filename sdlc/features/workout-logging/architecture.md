# Workout logging — Architecture

## Operations
| Operation | Method and path | Covers |
|---|---|---|
| `listExercises` | `GET /exercises` | CP-001/US-6.AC-1, CP-001/US-6.AC-3, CP-001/US-6.AC-4, CP-001/US-7.AC-2 |
| `createExercise` | `POST /exercises` | CP-001/US-7.AC-1, CP-001/US-7.AC-3, CP-001/US-7.AC-4, CP-001/US-7.AC-5, CP-001/US-7.AC-6, CP-001/US-7.AC-7, CP-001/US-7.AC-8, CP-001/US-7.AC-9 |
| `getPreviousPerformance` | `GET /exercises/{exerciseId}/previous-performance` | CP-001/US-5.AC-1, CP-001/US-5.AC-3, CP-001/US-5.AC-4, CP-001/US-2.AC-4 |
| `listWorkouts` | `GET /workouts` | CP-001/US-8.AC-1, CP-001/US-8.AC-2, CP-001/US-8.AC-5, CP-001/US-11.AC-1 |
| `createWorkout` | `POST /workouts` | CP-001/US-4.AC-1, CP-001/US-4.AC-3, CP-001/US-4.AC-4, CP-001/US-4.AC-5, CP-001/US-4.AC-6, CP-001/US-4.AC-8, CP-001/US-4.AC-9, CP-001/US-4.AC-10, CP-001/US-4.AC-11 |
| `getWorkout` | `GET /workouts/{workoutId}` | CP-001/US-2.AC-4, CP-001/US-4.AC-3, CP-001/US-8.AC-4 |
| `updateWorkout` | `PUT /workouts/{workoutId}` | CP-001/US-10.AC-1, CP-001/US-10.AC-2, CP-001/US-2.AC-4, CP-001/US-4.AC-9, CP-001/US-4.AC-10, CP-001/US-4.AC-11 |
| `deleteWorkout` | `DELETE /workouts/{workoutId}` | CP-001/US-11.AC-1, CP-001/US-2.AC-4 |

## Design

<!-- from: ARCH-001#d-6 -->
### <a id="d-6"></a>D-6: Derived views computed on read ([CP-001/BR-9](../../artifacts/fitness-tracker/CP-001.md#br-9))
- **Decision:** No stored PRs or calendar values. Each workout write also writes one *performance item* per exercise (that exercise's sets in that workout), in the same DynamoDB transaction. PRs and previous performance are computed from these items on every request using [COMP-1](../../artifacts/fitness-tracker/ARCH-001.md#comp-1).
- **Alternatives:** store PR values and update them on writes (complex on edit/delete of the PR set, risk of stale values).
- **Consequences:** edits and deletions are always reflected immediately ([CP-001/US-9.AC-4](../../artifacts/fitness-tracker/CP-001.md#us-9-ac-4)). A transaction holds at most 100 items, which caps the size of a workout — see [Q-3](../../artifacts/fitness-tracker/ARCH-001.md#q-3).

<!-- from: ARCH-001#d-8 -->
### <a id="d-8"></a>D-8: Time stored as local date-time with offset
- **Decision:** A workout stores `performedAt` as an ISO 8601 date-time with the user's UTC offset (e.g. `2026-11-19T18:30:00+02:00`) and a derived `localDate` (`2026-11-19`). The calendar groups by `localDate`; ordering uses the UTC instant.
- **Alternatives:** UTC only (a late-evening workout can land on the wrong calendar day).
- **Consequences:** satisfies [CP-001/NFR-10](../../artifacts/fitness-tracker/CP-001.md#nfr-10); the future-date check ([CP-001/BR-10](../../artifacts/fitness-tracker/CP-001.md#br-10)) compares UTC instants on the server, allowing 5 minutes of clock difference.

<!-- from: ARCH-002#d-8 -->
### <a id="d-8"></a>D-8: Previous performance in its own column, wrapping instead of clipping
- **Decision:** A set row has three columns, previous performance, reps and weight, with column weights, and the numbers in the theme's fixed-width figures. A cell that does not fit its column wraps to a second line; it is never clipped, ellipsised or scrolled sideways ([CP-002/US-4.AC-4](../../artifacts/visual-refresh/CP-002.md#us-4-ac-4)), at 360 dp and at the longest value ("5 × 1000" or longer, with the unit). Column headings are visible text hidden from accessibility, so no test locator changes.
- **Alternatives:** A horizontally scrolling row (the Change proposal says no sideways scrolling); shrinking the text to fit (below the theme's body size, which the contrast and size rules of the theme assume).
- **Consequences:** Rows can be two lines tall for a long value. The labels of ARCH-001 §3.2 for the three cells stay, so the existing log-workout tests keep finding their nodes.
