# Workout logging — UX

## Screens
<!-- from: UXD-002 §3 "Exercise details" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Exercise details | US-1 | "Back"; the exercise name; a card with the main and secondary muscle group | Exercise details |

<!-- from: UXD-002 §3 "Create exercise" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Create exercise | US-1 | "Name" at the top; "Main muscle group" and "Secondary muscle group" lists; "Save" in a bar at the bottom | Create exercise |

<!-- from: UXD-005 §3 "Log workout" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Log workout | US-1, US-2, US-4, US-5 | "Date and time"; one card per exercise: name, main muscle group and the previous workout's date; the headings Previous, Reps and kg ("+ kg" for a bodyweight exercise); a row per set with its number, the previous performance, the two fields and, from set 2 on, "Drop"; "Add set" with a plus icon. Under the cards "Add exercise" with a plus icon, then "Discard workout" in the error colour. "Save workout" stays in the bar at the bottom | Log workout |

<!-- from: UXD-005 §3 "Drop set" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Drop set | US-5 | "Drop" is a button that is on or off. On: a 2 dp accent border, and a line that joins the set's number to the one above | Log workout |

<!-- from: UXD-005 §3 "Exercise picker" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Exercise picker | US-4, US-6 | As today, with a card per exercise: the muscle picture (front and back), the name, the muscle groups in words, and an information button for the details; the card of the user's own exercise says "Custom" after the groups, for example "Back, arms · Custom", so that their own Pull-Up and the catalogue's can be told apart; "Create exercise" with a plus icon | Exercise picker |

<!-- from: UXD-005 §3 "Saved workout with unsaved changes" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Saved workout with unsaved changes | US-1 | A line at the top says so; "Discard changes" stands above "Delete workout". The buttons that remove a set or an exercise keep their place and are not drawn | Saved workout with unsaved changes |

<!-- from: UXD-005 §3 "Discard, confirmation" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Discard, confirmation | US-1 | A question as the title, what is lost, the workout's date and exercises, "Discard workout" on the error colour, "Cancel". "Discard changes" and changing a second saved workout use the same layout; the latter has "Save changes", "Discard changes" and "Cancel" | Discard workout, confirmation |

<!-- from: UXD-005 §3 "Log out, confirmation" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Log out, confirmation | US-1 | The same layout on Profile, with "Log out and discard" | Log out with an unfinished workout |

<!-- from: UXD-005 §3 "Calendar, saving" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Calendar, saving | US-3 | A ring in the day's cell in place of the dots; a card "Saving workout…" with the time and the exercises; "Log workout" disabled | Calendar, saving |

<!-- from: UXD-005 §3 "Calendar, not saved" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Calendar, not saved | US-3 | A warning mark in the day's cell; a card with an error border, "Not saved", "Try again" and "Open workout"; the button at the bottom says "Continue workout", or "Log workout" when only changes to a saved workout failed | Calendar, not saved |

<!-- from: UXD-005 §3 "Calendar, unsaved changes on a day" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Calendar, unsaved changes on a day | US-1 | A pencil next to the day's dots, and "Unsaved changes" on the workout's card, which still shows the saved sets. Here an unfinished workout exists too, so the button says "Continue workout" | Calendar, unsaved changes on a day |

<!-- from: UXD-005 §3 "PRs" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| PRs | US-4 | As today; a record without added weight shows its reps and date only | PRs with a bodyweight record |

<!-- from: UXD-005 §3 "Calendar, wide (web)" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Calendar, wide (web) | US-7, US-8, US-9 | The rail; the month, 560 px, with taller cells; the day panel fills the rest of the window, with the day as its title; "Log workout" at the bottom right of the panel, clear of its scrolling content | Web calendar |

<!-- from: UXD-005 §3 "Workout, wide (web), A" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Workout, wide (web), A | US-2, US-5, US-9 | Two columns of exercise cards; the exercise list always open on the right, so adding one needs no other screen; "Discard workout" and "Save workout" at the bottom right of the workout | Web workout A, exercise list open |

<!-- from: UXD-005 §3 "Workout, wide (web), B" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Workout, wide (web), B | US-2, US-5, US-9 | Two wider columns; "Add exercise" next to the date opens the exercise picker as on phones | Web workout B, two columns |

## Navigation

<!-- from: UXD-005 §4 -->
- **Leaving a workout** needs no question: the navigation works as today and the workout is kept. "Continue workout" opens it again.
- **Saving** goes to the calendar at once, on the workout's month with its day selected.
- **Not saved:** "Open workout" and, for a new workout, "Continue workout" open the same workout, with the message that it was not saved above the date.
- **Discarding** goes to the calendar.

## States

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
