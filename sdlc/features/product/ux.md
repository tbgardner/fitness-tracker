# Product — UX

## Screens

## Direction

<!-- from: UXD-002 §2 -->
- **Chosen:** direction A, "Iron", picked by the PM on 13 December 2026 from three directions (BRF-003 §11; board "Directions A, B and C"). This design keeps its look and makes it complete: every screen of [CP-002/US-1.AC-1](../../artifacts/visual-refresh/CP-002.md#us-1-ac-1), the wide web layout, the empty, loading and error states, and the icon and wordmark options.
- **Alternatives shown:** B "Clean" (light, calm) and C "Bold" (warm, sporty), on the same canvas. Not chosen by the PM; B would also have needed a light theme, which [CP-002/BR-2](../../artifacts/visual-refresh/CP-002.md#br-2) rules out.
- **Changed from the direction-A boards:** the "Top score" card on PRs and the "3 exercises · 11 sets" line on the calendar are gone (extras CP-002 doesn't ask for, [BRF-003/Q-2](../../artifacts/visual-refresh/BRF-003.md#q-2)), as is the date above "Calendar" (a new text). The muscle-group colours are new: the direction-A boards kept CP-001's Okabe-Ito colours, whose core colour (black) has no contrast on dark ([ARCH-002/D-7](../../artifacts/visual-refresh/ARCH-002.md#d-7)). Every touch target is 48 dp (the boards had 44).

## States

<!-- from: UXD-002 §5 -->
The words of every state are the existing message resources (ARCH-001 §3.1); this design gives them a place and a look, never new text. On the boards, brackets mark where an existing text goes.
- **Loading:** grey shapes where the content will be (the month's grid, rows, cards), in `surface_raised`, with no text and no spinner. Controls that need the data are not shown until it arrives.
- **Error:** the existing error message on a card with a 1 dp border and an icon, both in the `error` colour, at the top of the content, announced to screen readers (an alert). Form errors stay under their field, in the same colour.
- **Empty:** the calendar's empty month has its own card ("No workouts this month" and "Log workout", [CP-002/US-5.AC-3](../../artifacts/visual-refresh/CP-002.md#us-5-ac-3)). An empty PR list shows nothing: there is no existing message for it, and states add no new text. A day without workouts in the wide layout shows only "Log workout" ([CP-002/US-6.AC-6](../../artifacts/visual-refresh/CP-002.md#us-6-ac-6)).
- **Selected and today:** the selected day cell is filled with the accent and its number in `on_accent`; today has a 2 dp ring in `focus`, a shape no other cell has, plus ", Today" in its label ([ARCH-002/D-6](../../artifacts/visual-refresh/ARCH-002.md#d-6)). A selected today shows both.
- **Focus (keyboard, web):** a 2 dp ring in `focus` outside the control.
- **Disabled:** at 40% opacity, with its label still readable.

## Theme

<!-- from: UXD-002 §6 -->
`UXD-002-theme.yaml` holds the one dark theme: 12 colour roles, the six muscle-group colours, two font families, nine type styles, the spacing steps, four corner radii, the 48 dp touch target, the today ring and the dot sizes. [ARCH-002/D-2](../../artifacts/visual-refresh/ARCH-002.md#d-2)'s generator turns it into the app's `AppTheme`; no screen writes a colour, size, space or corner of its own ([CP-002/BR-3](../../artifacts/visual-refresh/CP-002.md#br-3), NFR-3). Roles: `background` (screens), `surface` (cards, the month, the day panel), `surface_raised` (inputs, secondary buttons, a day with workouts), `bar` (the navigation bar and bottom bars), `border`, `text`, `text_secondary` (previous performance, the legend), `text_muted` (labels, weekday headers), `accent` and `on_accent`, `error`, `focus`. Fonts: Barlow Condensed (600, 700) for headings, buttons and big numbers, Inter (400, 500, 600) for everything else; both are SIL Open Font License, bundled ([ARCH-002/D-11](../../artifacts/visual-refresh/ARCH-002.md#d-11)). Every number uses fixed-width figures.

## Accessibility

<!-- from: UXD-002 §7 -->
- **Contrast** (`check_ux.py`): text 15.7:1 on cards, secondary text 7.5:1, the accent 13.1:1 on cards, text on the accent 14.5:1, the error colour 7.6:1; every muscle-group colour at least 4.7:1 on `surface` and 4.1:1 on `surface_raised` (3:1 needed, [CP-002/NFR-1](../../artifacts/visual-refresh/CP-002.md#nfr-1)).
- **Muscle-group colours told apart:** the six differ in hue and partly in lightness; the closest pairs, chest and back (orange and blue) and legs and shoulders (green and pink), stay apart for the common colour-vision deficiencies. Colour is never alone: every dot has its name in the legend, the cell's label and the day's workout list ([CP-001/NFR-7](../../artifacts/fitness-tracker/CP-001.md#nfr-7)).
- **Touch targets:** every control at least 48 dp (navigation entries, day cells, icon buttons, set inputs, chips at 40 dp tall inside a 48 dp row).
- **Today** is a ring and a label, not colour alone ([CP-002/US-5.AC-1](../../artifacts/visual-refresh/CP-002.md#us-5-ac-1)).
- **Screen readers:** the wordmark is an image with the text "Liftbook" ([CP-002/US-8.AC-2](../../artifacts/visual-refresh/CP-002.md#us-8-ac-2)); the column headings of the set rows are hidden, because every cell has its full label (ARCH-002 §3.2).
