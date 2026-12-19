# Personal records — Architecture

## Operations
| Operation | Method and path | Covers |
|---|---|---|
| `listPersonalRecords` | `GET /personal-records` | CP-001/US-9.AC-1, CP-001/US-9.AC-2, CP-001/US-9.AC-3, CP-001/US-9.AC-4 |

## Design

<!-- from: ARCH-001#d-6 -->
### <a id="d-6"></a>D-6: Derived views computed on read ([CP-001/BR-9](../../artifacts/fitness-tracker/CP-001.md#br-9))
- **Decision:** No stored PRs or calendar values. Each workout write also writes one *performance item* per exercise (that exercise's sets in that workout), in the same DynamoDB transaction. PRs and previous performance are computed from these items on every request using [COMP-1](../../artifacts/fitness-tracker/ARCH-001.md#comp-1).
- **Alternatives:** store PR values and update them on writes (complex on edit/delete of the PR set, risk of stale values).
- **Consequences:** edits and deletions are always reflected immediately ([CP-001/US-9.AC-4](../../artifacts/fitness-tracker/CP-001.md#us-9-ac-4)). A transaction holds at most 100 items, which caps the size of a workout — see [Q-3](../../artifacts/fitness-tracker/ARCH-001.md#q-3).
