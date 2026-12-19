---
id: UXD-000
type: ux
title: "<same name as the Change proposal>"
version: 1
status: draft            # draft | in_review | approved | superseded
parents:
  - id: CP-000
    version: 1           # must be an approved version
theme: UXD-000-theme.yaml   # the theme data file (templates/ux-theme.yaml), approved with this artifact
mockups:                 # where the PM looks at and comments on the screens; one entry per board or page
  - { label: "<screen or direction>", link: "<URL of the design canvas, board or file>" }
owner: "<PM>"            # the PM approves the UX design (conventions: gates)
drafted_by: "<agent or person>"
created: YYYY-MM-DD
updated: YYYY-MM-DD
approved_by: null
approved_at: null
---

# <Title> — UX design

<!--
AGENT INSTRUCTIONS (delete when filled) — agents/ux.md
- Input: the approved Change proposal in `parents`, the constitution (its accessibility baseline and any visual rule), and for an
  existing product the screens as they are today (screenshots from the UI and e2e evidence).
- Decide how the product looks and how its screens are laid out; never what it does. A screen element the Change proposal doesn't
  ask for (a statistic, a new control) is an Open question for the PM, not part of the design.
- The words on screens and controls stay the Architecture's (§3.2 Screen texts): use the Change proposal's words in mockups; a label you
  need that neither gives is an Open question.
- Without an approved theme yet, show the PM 2–3 directions on the canvas and record the one chosen in §2.
- Every colour pair the theme uses for text or controls meets the constitution's accessibility baseline
  (check_ux.py computes the contrast).
-->

## 1. Summary
<!-- 3–5 sentences: the direction, what changes for users, which screens. -->

## 2. Direction
<!-- The direction chosen and why; the alternatives shown and why not. Name the mockups that show it. -->
- **Chosen:** 
- **Alternatives shown:** 

## 3. Screens
<!-- One row per screen. Stories: the Change proposal stories the screen serves (US-n). Mockup: the label of a `mockups` entry. -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| | | | |

## 4. Navigation
<!-- How users move between screens, per platform (phone, wide web window). -->

## 5. States
<!-- Per screen: empty, loading, error and other states a user sees. Texts are the Architecture's or Open questions. -->

## 6. Theme
<!-- What the theme file holds and how screens use it: every colour, type size, spacing and corner value comes from the
     theme, never written into screen code. Anything the theme doesn't cover is an Open question. -->

## 7. Accessibility
<!-- How the design meets the baseline: contrast (check_ux.py), touch targets, information not by colour alone, focus. -->

## 8. Open questions
<!-- Status: open | answered | dropped. The UX design cannot be approved with any "open". -->
| ID | Question | Owner | Status | Answer |
|---|---|---|---|---|
| <a id="q-1"></a>Q-1 | | PM | open | |

## Approval checklist
- [ ] The mockups show every screen in §3 in the chosen direction
- [ ] Nothing on a screen does more than the Change proposal asks; extras are open questions or dropped
- [ ] The theme file is approved and check_ux.py passes

## Changelog
| Version | Date | Author | Change |
|---|---|---|---|
| 1 | YYYY-MM-DD | | Initial draft |
