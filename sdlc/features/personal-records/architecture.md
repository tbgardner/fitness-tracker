# Personal records — Architecture

## Operations
| Operation | Method and path | Covers |
|---|---|---|
| `listPersonalRecords` | `GET /personal-records` | CP-001/US-9.AC-2, CP-001/US-9.AC-4, CP-005/US-4.AC-5, CP-005/US-4.AC-7, CP-005/US-4.AC-8, CP-005/US-4.AC-9, CP-005/US-4.AC-10, CP-005/US-5.AC-7 |

## Design

<!-- from: ARCH-001#d-6 -->
### <a id="d-6"></a>D-6: Derived views computed on read ([CP-001/BR-9](../../archive/fitness-tracker/CP-001.md#br-9))
- **Decision:** No stored PRs or calendar values. Each workout write also writes one *performance item* per exercise (that exercise's sets in that workout), in the same DynamoDB transaction. PRs and previous performance are computed from these items on every request using [COMP-1](../../archive/fitness-tracker/ARCH-001.md#comp-1).
- **Alternatives:** store PR values and update them on writes (complex on edit/delete of the PR set, risk of stale values).
- **Consequences:** edits and deletions are always reflected immediately ([CP-001/US-9.AC-4](../../archive/fitness-tracker/CP-001.md#us-9-ac-4)). A transaction holds at most 100 items, which caps the size of a workout — see [Q-3](../../archive/fitness-tracker/ARCH-001.md#q-3).

<!-- from: ARCH-005 §3.2 "PRs" -->
| Screen | Control | Text |
|---|---|---|
| PRs | Row of a PR without weight | "<reps> reps" and the date, for example "12 reps" and "11 December 2026", without a score |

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
