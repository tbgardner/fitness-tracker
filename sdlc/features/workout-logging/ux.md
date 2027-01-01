# Workout logging — UX

## Screens
In a wide window, Calendar, PRs and Profile show "Rest over" at the bottom right in the same size as the bar of the workout screen; on the calendar it stands above "Continue workout" ([UXD-006 §3](../../artifacts/rest-timer/UXD-006.md)).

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

<!-- from: UXD-006 §3 "Workout, rest running" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Workout, rest running | US-2, US-3, US-6 | Under "Date and time" a card with "Rest timer" and its switch; the rest time as a round button at the right of each exercise's name; the rest row directly under the set that started the rest, over the full width of the card. The buttons carry no words: "−15" and "+15", a round arrow for "Restart" and the "next track" sign for "Skip". A thin line at the top edge shrinks with the time | Rest running |

<!-- from: UXD-006 §3 "Workout, entering the next set" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Workout, entering the next set | US-3 | The rest row stands right above the set that is being entered | Entering the next set |

<!-- from: UXD-006 §3 "Workout, rest over" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Workout, rest over | US-3, US-4 | The row changes between lime and dark 4 times in 2 seconds and stays lime; "Rest over" is readable in both. It keeps the restart button | Rest over |

<!-- from: UXD-006 §3 "Workout, rest row out of sight" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Workout, rest row out of sight | US-3, US-4 | When less than half of the row is visible, because the user scrolled or the keyboard covers it, the same row stands as a bar above "Save workout", or directly above the keyboard. It goes when the row is visible again. Only one of the two is ever shown, and the one that is shown flashes | Rest row out of sight |

<!-- from: UXD-006 §3 "Trying it" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Trying it | US-2, US-3, US-4 | The rest row, its move to the next set, the bar and the flash working, with a rest shortened to 10 seconds | Play me: the rest between the sets |

<!-- from: UXD-006 §3 "Calendar, PRs, Profile, exercise picker: rest over" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Calendar, PRs, Profile, exercise picker: rest over | US-4 | A lime bar above the navigation (in the picker at the bottom), as one button that opens the workout; it flashes like the row. While the rest still runs, these screens show nothing of it | Rest over on another screen |

<!-- from: UXD-006 §3 "Workout, rest timer off" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Workout, rest timer off | US-1, US-6 | The switch is off; no rest times and no rest row | Rest timer off |

<!-- from: UXD-006 §3 "Changing a rest time" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Changing a rest time | US-6 | A tap on the rest time opens a row under the exercise's name: minus, the time, plus, and a line that says it is kept. Each tap is 0:15 and counts at once; another tap on the rest time closes the row | Changing a rest time |

<!-- from: UXD-006 §3 "Notifications, explanation" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Notifications, explanation | US-5 | A screen of its own before the phone's question, with one button, "Continue"; the phone's own question follows | Before the phone asks for permission |

<!-- from: UXD-006 §3 "Workout, notifications refused" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Workout, notifications refused | US-5 | A line on the "Rest timer" card with a link to the phone's settings | Notifications refused |

<!-- from: UXD-006 §3 "Rest alert" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Rest alert | US-5 | The phone draws it: title "Rest over", text the exercise's name | Rest alert on a locked phone |

<!-- from: UXD-006 §3 "Saved workout" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Saved workout | US-1, US-7 | No switch, no rest times. The time since the set before stands between the two sets; for the first set of a later exercise it stands under the headings and names the exercise before | Saved workout, time between sets |

<!-- from: UXD-006 §3 "Workout, wide (web)" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Workout, wide (web) | US-1, US-2, US-3, US-4, US-6 | The switch next to the date; the rest row in the exercise's card as on phones. Out of sight, it stands 440 px wide at the bottom right, above "Discard workout" and "Save workout" | Web, rest running |

## Navigation

<!-- from: UXD-005 §4 -->
- **Leaving a workout** needs no question: the navigation works as today and the workout is kept. "Continue workout" opens it again.
- **Saving** goes to the calendar at once, on the workout's month with its day selected.
- **Not saved:** "Open workout" and, for a new workout, "Continue workout" open the same workout, with the message that it was not saved above the date.
- **Discarding** goes to the calendar.

<!-- from: UXD-006 §4 -->
- **"Rest over" on another screen** and **a tap on the rest alert** open the workout as "Continue workout" does.
- **"Continue"** on the explanation returns to the workout, whatever the user answers to the phone's question.
- **"Open phone settings"** opens Fiare's page in the phone's settings; the line goes when the user returns with notifications allowed.

## States

<!-- from: UXD-005 §5 -->
- **Loading:** grey shapes as today, for a selected day's sets too.
- **Saving:** the ring turns. With reduced motion set on the device it stands still; the words carry the meaning.
- **Error:** a day's sets that can't be loaded show the exercises and the existing error message on the card. Field errors stay under their row.
- **Empty:** an empty month and an empty day have a text and no button. A new workout without exercises shows "Date and time", the "Rest timer" switch when the rest timer is offered ([CP-006/BR-1](../../artifacts/rest-timer/CP-006.md#br-1)), and "Add exercise".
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

<!-- from: UXD-006 §5 -->
- **No rest running:** no rest row; the workout looks as in "Changing a rest time".
- **The row opens** once a tap that left the field has done its work, so a tap on the next set's field reaches that field. The sets below move down by the height of the row; the cursor stays in its field and the screen doesn't scroll by itself.
- **The next set is finished:** the row moves under that set. When no set follows, it is the last row before "Add set".
- **The set that started the rest is removed:** the row stays in the same place; with the whole exercise removed, the bar at the bottom stands in for it.
- **Rest over:** the lime row stays until the next set is finished, "Restart" is chosen, or the workout is saved or discarded.
- **Empty:** a new workout without exercises shows the date, the switch and "Add exercise".
- **Loading:** an exercise and its rest time appear together. Without a connection and without a copy on the device, the rest time of the last known list is shown; no error.
- **Error:** a rest time or the switch that can't be sent shows nothing; it is sent later ([US-6.AC-6](../../artifacts/rest-timer/CP-006.md#us-6-ac-6)).
- **Limits:** at 0:15 the minus and at 10:00 the plus are disabled; so is "+15 s" when more than 10:00 would be left.
- **Reduced motion:** no flash; the row turns lime at once, it opens without sliding, and the thin line changes in steps of one second.
- **New words** ([Q-2](../../artifacts/rest-timer/UXD-006.md#q-2)):

| Where | Text |
|---|---|
| Switch | Rest timer |
| Rest time of an exercise | 3:00; for screen readers "Rest time of Back Squat: 3:00" |
| Changing it | Rest time; Kept for Back Squat in your next workouts too. For screen readers "15 seconds less", "15 seconds more" |
| Rest row and bar | −15; +15. For screen readers "15 seconds less", "15 seconds more", "Restart", "Skip" and "Rest, time left"; on the web "Restart" and "Skip" also show when the mouse rests on the button |
| End of the rest, in the app and in the rest alert | Rest over |
| Explanation | Know when your rest is over. Fiare can send you a notification when a rest ends while your phone is locked or you use another app. Your phone asks for permission next. Button: Continue |
| Notifications refused | Notifications are off, so there is no alert while the app is closed. Link: Open phone settings |
| Saved workout | 3:20 since set 1; 3:10 since the last set of Back Squat |
