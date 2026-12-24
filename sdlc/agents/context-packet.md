---
card: context-packet
version: 3
---

# Context packet

The context packet is everything an agent gets for one task in steps 5–6. **It is built by a tool, never by hand or by an agent**, so two runs on the same inputs give byte-identical packets. Whichever runtime runs the agent, the agent starts from the same knowledge.

```
python sdlc/tools/build_context.py <PLAN-NNN.yaml> <TASK-n> --role <implementation-test|coder|reviewer> [-o packet.md]
```

The tool exits with code 1 if any reference can't be resolved, or if the plan or one of its parents is not `approved` (`--allow-draft` turns that check off, for trying things out only).

## Contents, in this order
1. **Header:** plan ID and version, task ID, role, and a `packet_hash` (SHA-256 of everything below it). Review records and hand-over reports quote the hash, so any result can be traced to exactly what the agent saw.
2. **Instructions:** the full text of `_shared.md` and the role card.
3. **Task:** the task entry from the Plan, verbatim YAML.
4. **Paths:** what this role may change and what it may only read (see *Roles* below). When `sdlc/scope.yaml` exists, the paths come from the task's components.
5. **Test cases:** every case in the task's `writes_tests` and `tests`, verbatim from the Test design (given / when / then / examples / level).
6. **Architecture items:** the text of every decision (`implements.decisions`), business rule (`implements.rules`) and access pattern (`implements.access_patterns`) the task builds, and the contract slice of every operation (`implements.operations`), with the `parameters` its path shares between operations.
7. **Context:** each entry of the task's `context`, resolved as below, in the order the Plan lists them.
8. **Sources:** every file used, with its version and SHA-256.

An item referenced more than once under the same key (for example a decision in `implements` and again in `context`) is included once, in the first section where it appears; later mentions point back to it.

## How `context` entries resolve
| Entry form | Example | Resolves to |
|---|---|---|
| `<ART> §N` / `§N.M` | `ARCH-001 §5.2` | The Markdown section whose heading starts with that number, down to the next heading at the same or a higher level |
| `<ART> §N <ITEM>` | `ARCH-001 §4 D-7`, `ARCH-001 §5.3 AP-9` | The block of the item with that anchor: a heading block, or a table row together with the table's header |
| `<ART>/<ITEM>` | `CP-001/US-4`, `CP-001/BR-3` | The item's definition: a story (with all its ACs), a table row, or a list item |
| `<ART> strategy` | `TST-001 strategy` | The Test design's `strategy` block |
| `<ART> cases in tests` / `in writes_tests` | `TST-001 cases in tests` | Already in section 5, so it adds nothing |
| `<file>.yaml#<JSON pointer>` | `ARCH-001.openapi.yaml#/paths/~1profile` | That node, plus every `$ref` it reaches, followed transitively, so the slice stands on its own |
| `<file>` | `ARCH-001-catalogue.yaml` | The whole file |

Artifacts are looked up next to the Plan (`sdlc/artifacts/<feature>/`): `<ART>.md`, then `<ART>.yaml`.

## Roles
| Role | May change | Reads | Never gets |
|---|---|---|---|
| `implementation-test` | The acceptance-test path (`acceptance_tests` in `sdlc/scope.yaml`, default `tests/acceptance/**`) and its support code, nothing else | Change proposal items, the cases it writes, the strategy, the contract | Implementation code of the task under test, beyond its public interfaces |
| `coder` | The paths of the task's components (from `sdlc/scope.yaml`) | Everything in the packet; the acceptance tests for its cases, which are read-only | Permission to change the acceptance-test path or `sdlc/artifacts/**` |
| `reviewer` | Nothing in the repository; it writes only the review record | The packet, the diff, pipeline results and earlier review rounds, which the orchestrator adds after the packet | The coder's transcript |

## What is *not* in a packet
- Other tasks' descriptions, unless the task's `context` points at them.
- Conversation history of any agent, the orchestrator's own reasoning, or memory.
- Secrets. Agents get credentials only through the pipeline's secret store at run time.
