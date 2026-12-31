# Product — UX

## Screens

<!-- from: UXD-007 §3 "Home page, wide" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Home page, wide | US-1, US-2, US-6 | The wordmark at the top; headline, introduction and "Get started" in the middle; three columns, each a picture with its text under it; "Your account"; the privacy notice and the contact address | B, wide window |

<!-- from: UXD-007 §3 "Home page, phone" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Home page, phone | US-1, US-2, US-6 | The same in one column; each picture stands above its text | B, phone |

## Direction

<!-- from: UXD-002 §2 -->
- **Chosen:** direction A, "Iron", picked by the PM on 13 December 2026 from three directions (BRF-003 §11; board "Directions A, B and C"). This design keeps its look and makes it complete: every screen of [CP-002/US-1.AC-1](../../archive/visual-refresh/CP-002.md#us-1-ac-1), the wide web layout, the empty, loading and error states, and the icon and wordmark options.
- **Alternatives shown:** B "Clean" (light, calm) and C "Bold" (warm, sporty), on the same canvas. Not chosen by the PM; B would also have needed a light theme, which [CP-002/BR-2](../../archive/visual-refresh/CP-002.md#br-2) rules out.
- **Changed from the direction-A boards:** the "Top score" card on PRs and the "3 exercises · 11 sets" line on the calendar are gone (extras CP-002 doesn't ask for, [BRF-003/Q-2](../../archive/visual-refresh/BRF-003.md#q-2)), as is the date above "Calendar" (a new text). The muscle-group colours are new: the direction-A boards kept CP-001's Okabe-Ito colours, whose core colour (black) has no contrast on dark ([ARCH-002/D-7](../../archive/visual-refresh/ARCH-002.md#d-7)). Every touch target is 48 dp (the boards had 44).

<!-- from: UXD-004 §2 -->
- **Chosen:** direction A, "Iron", approved with [UXD-002](../../archive/visual-refresh/UXD-002.md) and unchanged. The boards are drawn from the controls the app has today (fields, buttons, text buttons, checkbox and error card of `app/.../ui/Controls.kt`), not from the older boards of UXD-002, which differ from them in details.
- **Order of the screen:** Apple and Google first, email and password below, as the PM decided in [BRF-004](../../artifacts/social-sign-in/BRF-004.md).
- **Button style:** both buttons are white with a dark title. Apple allows only its white style on a dark background, and its button may be no smaller than another sign-in button. Google's button must be at least as prominent as the other providers', so Google's white "light" theme goes with it, not its dark one. "Log in" and "Sign up" keep the accent.
- **Alternatives shown:** none, as the theme is approved and the providers' rules leave one pair of styles.

<!-- from: UXD-005 §2 -->
- **Chosen:** direction A, "Iron" ([UXD-002](../../archive/visual-refresh/UXD-002.md)), unchanged. The boards are drawn from the controls the app has today.
- **Alternatives shown:** two layouts of the wide workout screen, A with the exercise list always open and B with two wider columns ([Q-1](../../artifacts/logging-and-calendar/UXD-005.md#q-1)).

<!-- from: UXD-007 §2 -->
- **Chosen:** the look is direction A, "Iron" ([UXD-002](../../archive/visual-refresh/UXD-002.md)), unchanged, with layout B: the headline in the middle and the three pictures side by side under it ([Q-1](../../artifacts/public-home-page/UXD-007.md#q-1)). In a wide window a visitor sees what Fiare does almost at once. Boards "B, wide window" and "B, phone".
- **Alternatives shown:** layout A, one picture at a time, with text and picture side by side (boards "A, wide window" and "A, phone"). Not chosen: in a wide window the page is about half as long again.

<!-- from: UXD-006 §2 -->
- **Chosen:** direction A, "Iron" ([UXD-002](../../archive/visual-refresh/UXD-002.md)), unchanged, with the rest between the sets ([Q-1](../../artifacts/rest-timer/UXD-006.md#q-1)). The boards build on the approved workout screen and calendar of [UXD-005](../../artifacts/logging-and-calendar/UXD-005.md). The phone boards are drawn 360 dp wide, the narrowest phone.
- **Alternatives shown:** a bar at the bottom of the screen, above "Save workout", and one at the top, both with a flash over the whole screen (the canvas's page "Not chosen").

## States

<!-- from: UXD-002 §5 -->
The words of every state are the existing message resources (ARCH-001 §3.1); this design gives them a place and a look, never new text. On the boards, brackets mark where an existing text goes.
- **Loading:** grey shapes where the content will be (the month's grid, rows, cards), in `surface_raised`, with no text and no spinner. Controls that need the data are not shown until it arrives.
- **Error:** the existing error message on a card with a 1 dp border and an icon, both in the `error` colour, at the top of the content, announced to screen readers (an alert). Form errors stay under their field, in the same colour.
- **Empty:** the calendar's empty month has its own card with the text "No workouts this month" and no button ([CP-005/US-8.AC-2](../../artifacts/logging-and-calendar/CP-005.md#us-8-ac-2)). An empty PR list shows nothing: there is no existing message for it, and states add no new text. A day without workouts in the wide layout shows a text and no button ([CP-005/US-8.AC-4](../../artifacts/logging-and-calendar/CP-005.md#us-8-ac-4)).
- **Selected and today:** the selected day cell is filled with the accent and its number in `on_accent`; today has a 2 dp ring in `focus`, a shape no other cell has, plus ", Today" in its label ([ARCH-002/D-6](../../archive/visual-refresh/ARCH-002.md#d-6)). A selected today shows both.
- **Focus (keyboard, web):** a 2 dp ring in `focus` outside the control.
- **Disabled:** at 40% opacity, with its label still readable.

<!-- from: UXD-005 §5 -->
- **Loading:** grey shapes as today, for a selected day's sets too.
- **Saving:** the ring turns. With reduced motion set on the device it stands still; the words carry the meaning.
- **Error:** a day's sets that can't be loaded show the exercises and the existing error message on the card. Field errors stay under their row.
- **Empty:** an empty month and an empty day have a text and no button. A new workout without exercises shows "Date and time" and "Add exercise".
- **Next set:** an empty row appears under the last one without moving the focus or scrolling the screen.
- **New words** ([Q-2](../../artifacts/logging-and-calendar/UXD-005.md#q-2)):

| Where | Text |
|---|---|
| Calendar button | Continue workout |
| Workout screen | Discard workout; Discard changes; This workout has unsaved changes. |
| Set row | Drop; for screen readers "Set 2 is a drop of set 1" |
| Discard, confirmation | Discard this workout? Everything you entered in it is removed from this device. You can’t undo this. |
| Discard changes, confirmation | Discard your changes? The workout stays as it was last saved. You can’t undo this. |
| A second saved workout | Save your other changes first? You have unsaved changes in your workout of 8 December. |
| Log out, confirmation | Log out and discard your workout? You have a workout that isn’t saved. It is removed from this device when you log out. Button: Log out and discard |
| Calendar, saving and not saved | Saving workout…; Not saved; Try again; Open workout; Unsaved changes |
| Empty day | No workouts on this day |
| Exercise card of a custom exercise | Custom |

## Theme

<!-- from: UXD-004 §6 -->
`UXD-004-theme.yaml` is UXD-002's theme with every value unchanged, plus the block `provider_buttons`. It is a full copy because the product has one theme file, the latest approved one. The new block holds the values the two providers prescribe, for these two buttons only: height, white fill, title colours, Google's stroke, the title's font and size, and the place of the logo. The corner is the theme's `medium`, as on every other button, which both providers allow.

- **Title:** Google asks for Google Sans Medium; Apple allows another font but wants the title at 43% of the button's height, so both titles are Google Sans Medium at 21 sp in a 48 dp button. The font is on Google Fonts under the SIL Open Font License and is bundled like Barlow Condensed and Inter; only the letters of the two titles are needed, which keeps the web app small.
- **Logos:** the app uses the providers' own files, unchanged: Apple's logo for buttons with text from [Apple Design Resources](https://developer.apple.com/design/resources/) (black, the file as high as the button, its own padding kept), and Google's "G" from the files of its [branding guidelines](https://developers.google.com/identity/branding-guidelines) (standard colours). The logos on the boards are stand-ins that only show place and size.
- **Rules followed:** [Apple's button rules](https://developer.apple.com/design/human-interface-guidelines/sign-in-with-apple) and Google's guidelines above, read on 2026-12-25. App Review looks at custom Apple buttons, and Google checks its button when it verifies the app, so [CP-004/NFR-5](../../artifacts/social-sign-in/CP-004.md#nfr-5)'s manual check before a release covers both.

<!-- from: UXD-005 §6 -->
`UXD-005-theme.yaml` is UXD-004's theme with every value unchanged, plus the block `muscle_picture`: the neutral grey, the strength of the secondary muscle group and the height. The picture is drawn by the app from simple shapes, not an image file, so it costs almost no download size and works for custom exercises. It uses the muscle-group colours of the calendar.

<!-- from: UXD-007 §6 -->
`UXD-007-theme.yaml` is UXD-005's theme with every value unchanged, plus the block `home_page`: the headline, which is larger than the app's titles, the text sizes, the widths and the gaps of the page. The home page is plain HTML, so its style sheet repeats the theme's values.

<!-- from: UXD-006 §6 -->
`UXD-006-theme.yaml` is UXD-007's theme with every value unchanged, plus the block `rest_timer`: the sizes of the rest row, its buttons and the rest time, and the flash. It adds no colour; the block names the roles it uses.

## Accessibility

<!-- from: UXD-002 §7 -->
- **Contrast** (`check_ux.py`): text 15.7:1 on cards, secondary text 7.5:1, the accent 13.1:1 on cards, text on the accent 14.5:1, the error colour 7.6:1; every muscle-group colour at least 4.7:1 on `surface` and 4.1:1 on `surface_raised` (3:1 needed, [CP-002/NFR-1](../../archive/visual-refresh/CP-002.md#nfr-1)).
- **Muscle-group colours told apart:** the six differ in hue and partly in lightness; the closest pairs, chest and back (orange and blue) and legs and shoulders (green and pink), stay apart for the common colour-vision deficiencies. Colour is never alone: every dot has its name in the legend, the cell's label and the day's workout list ([CP-001/NFR-7](../../archive/fitness-tracker/CP-001.md#nfr-7)).
- **Touch targets:** every control at least 48 dp (navigation entries, day cells, icon buttons, set inputs, chips at 40 dp tall inside a 48 dp row).
- **Today** is a ring and a label, not colour alone ([CP-002/US-5.AC-1](../../archive/visual-refresh/CP-002.md#us-5-ac-1)).
- **Screen readers:** the wordmark is an image with the text "Fiare" ([CP-002/US-8.AC-2](../../archive/visual-refresh/CP-002.md#us-8-ac-2)); the column headings of the set rows are hidden, because every cell has its full label (ARCH-002 §3.2).

<!-- from: UXD-004 §7 -->
- **Contrast:** the theme's pairs pass `check_ux.py` as before. On the white buttons the Apple title has 21:1 and the Google title 16.5:1; the white fill has 19.1:1 on the background.
- **Touch targets:** every control is at least 48 dp high, the two buttons included, with 12 dp between them.
- **Screen readers:** each provider button is read by its title alone; its logo is decorative. The order read is the order shown. The cancelled message and the Apple note are announced politely, the failed message as an alert, like the messages of today.
- **Not by colour alone:** a failed sign-in has an icon and words; the checkbox that was missed has a border and a message; a disabled "Confirm deletion" is also marked disabled.
- **Keyboard (web):** the order is Apple, Google, the form; each button gets the theme's 2 dp focus ring, outside the button, where the accent stands on the dark background.

<!-- from: UXD-005 §7 -->
- **Contrast:** the theme's pairs pass `check_ux.py` as before.
- **Not by colour alone:** the muscle groups stand in words next to the picture; a drop has a line and an on/off state; saving, not saved and unsaved changes each have their own mark and words. On the selected day the dots sit on a dark tile, so that they stay visible on the accent.
- **Touch targets:** every control is at least 48 dp; the filter chips keep their 40 dp in a 48 dp row.
- **Narrow phones:** at 360 dp the previous performance, reps and weight of a set stay visible without scrolling sideways ([CP-002/US-4.AC-4](../../archive/visual-refresh/CP-002.md#us-4-ac-4)); a long previous performance wraps onto a second line.
- **Screen readers:** the fields keep their full names ("Back Squat set 1 reps") although the words are no longer drawn inside them ([Q-3](../../artifacts/logging-and-calendar/UXD-005.md#q-3)). "Saving workout…" is announced politely, "Not saved" as an alert. The two arrows read "Previous month" and "Next month".
- **Keyboard (web):** in a set row the order is reps, weight, Drop, then the next row.

<!-- from: UXD-007 §7 -->
- **Contrast:** the theme's pairs pass `check_ux.py`; the page uses only those.
- **Links** are underlined, so they don't differ by colour alone. Every link outside a sentence, and the button, is at least 48 px high.
- **Focus:** the 2 px ring in `focus` around links and the button.
- **Structure:** one main heading, a heading per part, and the reading order of the phone layout.
- **Small windows:** at 360 px nothing scrolls sideways; checked in the mockups of both layouts.
- **Motion:** none.

<!-- from: UXD-006 §7 -->
- **Contrast:** the theme's pairs pass `check_ux.py` as before; "Rest over" is `on_accent` on `accent`, and `accent` on `surface` in the dark phase of the flash.
- **Flash:** 2 flashes a second, below the limit of 3, for 2 seconds, on the rest row or bar only.
- **Not by colour or movement alone:** "Rest over" stands in words, and a phone vibrates.
- **Buttons without words:** each has a name for screen readers. "Rest over" stays in words, since [US-4.AC-1](../../artifacts/rest-timer/CP-006.md#us-4-ac-1) and the accessibility baseline need more than a colour.
- **Touch targets:** every control is at least 48 dp; the rest time's button is drawn 40 dp high in a 48 dp target.
- **Narrow phones:** at 360 dp the row holds "10:00" and all four buttons in one row, and a set row keeps all its columns. With larger text set on the phone the buttons move to a second row.
- **Screen readers:** the time left is read only when the user moves to it; "Rest over" is announced as an alert.
- **Keyboard (web):** the rest row comes between the two sets in the tab order; the bar comes after the exercises.
