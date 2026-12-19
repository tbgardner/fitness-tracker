# Cadence: flow or PI planning — design

Status: **decided 2026-12-11; build steps 1–2 done** (templates/pi.yaml, tools/check_pi.py run by sdlc-validate.sh,
the constitution's `cadence`, conventions: Constitution rule 5 and PI section, tools/readiness.py in `sdlc/run status`;
LESSONS L-008, L-009). Steps 3–5 below are still to build.

## Goal
- Use the framework with **PI planning** (a PI of N sprints, a planning event, PI objectives) on commercial projects, or **without it** (continuous flow) where the team can move faster.
- Switching mode changes **no** core artifact, template rule or checker. The core stays cadence-free.

## Starting point
The core has no notion of time. Work is grouped as Brief → Change proposal → Architecture/TST → Plan → milestones → waves, and acceptance is per milestone. That is flow mode already. So flexibility means an **optional time layer on top**, not changing the core to fit sprints.

What running BRF-001 showed:
- Agents implement fast. The bottleneck is **human gate time** (Change proposal, Architecture, TST and Plan approvals, open questions, escalations) and how ready the upstream artifacts are (LESSONS §3: open questions cost the most).
- PLAN-001 reached v26 and ARCH-001 v15. Artifacts written far ahead of the work go stale.

So both modes plan around one constraint: **approved artifacts must be ready shortly before the agents need them, and no earlier than that.**

## Decisions (2026-12-11)
1. The schedule is a **separate PI record** (`sdlc/pi/PI-NNN.yaml`), never a field on Plan milestones, so rescheduling doesn't create Plan versions.
2. `cadence` lives in the **constitution** (a product decision, approved by tech lead and PM).
3. **One-sprint lookahead.**
4. Agents **may pull work from later sprints** when they run ahead, but only for milestones whose artifacts are already approved.
5. **The client chooses** release per milestone or per PI: `release` in each PI record.

## The two modes

| | `flow` (default) | `pi` |
|---|---|---|
| Unit of commitment | One Brief at a time | PI objectives = Briefs and milestones for N sprints |
| When planning happens | When a Brief is pulled | Short PI planning event + rolling lookahead each sprint |
| Limit on work | `planning_wip`: Briefs between intake and an approved Plan | PM and tech-lead gate hours per sprint (`capacity`) |
| Ready rule | A Plan is approved before its tasks start (as today) | Artifacts for SPR-k+1 approved by the end of SPR-k |
| Acceptance (step 7) | Per milestone, when it's done | Per milestone; demoed at the sprint review that follows |
| Release (step 8) | Per milestone or continuous | `per_milestone` or `per_pi`, the client's choice |
| Extra artifact | none | `PI-NNN.yaml` |
| What to approve next | `readiness.py`: Briefs in planning, warning above `planning_wip` | `readiness.py`: due by the end of the current sprint, overdue |

### PI mode, in practice
- **Before the event (1–2 weeks):** the PM prepares the Briefs for the PI; the constitution is checked.
- **PI planning (2–3 days):** objectives, dependencies, risks, capacity. Change proposal → Architecture → TST → Plan approved for SPR-1 only; Briefs for later sprints go in `briefs_ready`. Output: the approved PI record.
- **Each sprint k:** agents implement SPR-k (`sdlc/run wave`); humans approve what SPR-k+1 needs (`sdlc/run status` lists it); sprint review shows the ACC reports of the milestones done in SPR-k. Changes to objectives or the schedule = new PI version.
- **End of PI:** usage report per Brief + new LESSONS entries. The next PI's capacity comes from measured gate minutes.

The rules are in conventions (PI section); the format in `templates/pi.yaml`.

## Build order (each reviewed before the next)
1. ~~`templates/pi.yaml` + `check_pi.py` (in sdlc-validate.sh) + conventions + constitution field.~~ Done 2026-12-11 (L-008).
2. ~~**Readiness check**: `tools/readiness.py`, standalone or at the end of `sdlc/run status`.~~ Done 2026-12-11 (L-009).
3. **Wave gating by sprint:** with `cadence: pi`, `sdlc/run wave next` offers only waves whose milestones are scheduled in the current sprint or earlier. `--ahead` lets agents pull later milestones forward, only when their Plan is approved (decision 4).
4. **Gate-load report:** `usage_report.py --pi PI-NNN` sums logged human minutes per sprint and role against `capacity`. Needs human minutes logged reliably (LESSONS "Still open"), plus usage attribution for PI work: a `pi_planning` phase and `PI-NNN` subjects going to `product.yaml`.
5. **Acceptance card (step 7):** group the ACC reports per sprint for the sprint review; a `per_pi` release collects every milestone accepted in the PI.

Proposed, not decided yet: risks may be `open` while the PI record is a draft (ROAMed by approval); dependencies get `requested | committed | done` and `affects: [OBJ-n | PLAN-NNN/MS-n]`, and a committed objective that relies on a dependency that is only `requested` is flagged; an optional `ref:` links a dependency or risk to a question in a Change proposal or Architecture.
