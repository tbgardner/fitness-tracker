# Look, navigation and brand — UX

## Screens
<!-- from: UXD-002 §3 "Calendar (phone)" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Calendar (phone) | US-1, US-2, US-3, US-5 | Title; the month card (previous and next month, weekday headers, day cells with dots); the legend; the selected day's workouts on a card below the month; "Log workout" floating bottom right above the navigation bar, outside the scrolling area | Calendar |

<!-- from: UXD-002 §3 "Log workout" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Log workout | US-1, US-4 | Title; "Date and time"; one card per exercise: name, its muscle groups, the previous workout's date line (or "First time logging this exercise"), the column headings Previous, Reps, kg, one row per set with three equal columns, "Add set to …"; "Add exercise"; "Save workout" in a bar at the bottom. The screen scrolls; the bottom bar stays | Log workout |

<!-- from: UXD-002 §3 "Exercise picker" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Exercise picker | US-1 | "Search exercises" at the top; muscle-group filter chips that wrap; one row per exercise with its dot, its name and a "Details of …" button; "Create exercise" | Exercise picker |

<!-- from: UXD-002 §3 "Exercise details" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Exercise details | US-1 | "Back"; the exercise name; a card with the main and secondary muscle group | Exercise details |

<!-- from: UXD-002 §3 "Create exercise" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Create exercise | US-1 | "Name" at the top; "Main muscle group" and "Secondary muscle group" lists; "Save" in a bar at the bottom | Create exercise |

<!-- from: UXD-002 §3 "PRs" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| PRs | US-1, US-2 | Filter chips at the top; one card per PR: dot, exercise, muscle group, the set as "<reps> × <weight>" in the display face, the score under it | PRs |

<!-- from: UXD-002 §3 "Profile" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Profile | US-1, US-2 | "Log out" at the top; "Delete account" at the bottom, in the error colour | Profile |

<!-- from: UXD-002 §3 "Log in" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Log in | US-1, US-8, US-9 | The wordmark in place of today's "Fitness tracker" heading; "Email", "Password", "Log in"; "Forgot password"; "Sign up" at the bottom | Log in |

<!-- from: UXD-002 §3 "Sign up" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Sign up | US-1, US-8 | Wordmark; title; "Email", "Password"; the privacy-notice checkbox with its existing text; "Sign up" | Sign up |

<!-- from: UXD-002 §3 "Verify your email (and the code entry after sign-up)" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Verify your email (and the code entry after sign-up) | US-1, US-8 | Wordmark; title; the existing message; "Code"; "Verify" | Verify your email |

<!-- from: UXD-002 §3 "Password reset" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Password reset | US-1, US-8 | Wordmark; title; "Email" and "Send reset code"; then "Code", "New password", "Change password" | Password reset |

<!-- from: UXD-002 §3 "States on every screen" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| States on every screen | US-1 | Loading, error and empty, shown on Calendar and PRs (§5) | States |

<!-- from: UXD-002 §3 "Calendar, wide (web, 1024 px or more)" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Calendar, wide (web, 1024 px or more) | US-2, US-3, US-6, US-8 | The rail on the left (wordmark, Calendar, PRs, Profile); the title and "Log workout" at the top; the month (560 px) and its legend, and next to it the day panel with the selected day's workouts: per workout its time, then per exercise its name and its sets as "<reps> × <weight>". The day panel scrolls when its workout is taller than the window | Web calendar |

<!-- from: UXD-002 §3 "App icon" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| App icon | US-7 | Option A, "Plate on lime" ([Q-1](../../archive/visual-refresh/UXD-002.md#q-1)): a dark barbell side on the accent, rounded square; the Android adaptive icon, the iOS icon set and the web favicon are drawn from it ([ARCH-002/D-11](../../archive/visual-refresh/ARCH-002.md#d-11)) | App icon options |

<!-- from: UXD-002 §3 "Wordmark" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Wordmark | US-8, US-9 | Option 1, "Badge and name" ([Q-2](../../archive/visual-refresh/UXD-002.md#q-2)): icon A's badge, then "Fi" in `text` and "are" in `accent`, upper case in the display face | Wordmark options |

<!-- from: UXD-007 §3 "Home page, wide" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Home page, wide | US-1, US-2, US-6 | The wordmark at the top; headline, introduction and "Get started" in the middle; three columns, each a picture with its text under it; "Your account"; the privacy notice and the contact address | B, wide window |

<!-- from: UXD-007 §3 "Home page, phone" -->
| Screen | Stories | Layout | Mockup |
|---|---|---|---|
| Home page, phone | US-1, US-2, US-6 | The same in one column; each picture stands above its text | B, phone |

## Navigation

<!-- from: UXD-002 §4 -->
- **Phone, and the web below 1024 px:** the navigation bar at the bottom of Calendar, PRs and Profile: three entries of icon and name, each at least 48 dp tall; the current one in the accent colour on a pill and marked as current ([CP-002/US-2.AC-1](../../archive/visual-refresh/CP-002.md#us-2-ac-1)). Screens opened from these (Log workout, the exercise screens) cover the bar and return to where they were opened from. The exercise screens do so now ([CP-002/US-2.AC-8](../../archive/visual-refresh/CP-002.md#us-2-ac-8)); Log workout keeps the bar until it has a Back control.
- **Web, 1024 px and wider:** the same three entries in a rail on the left, 240 px wide, with the wordmark on top; the current entry is filled with the accent ([CP-002/US-2.AC-6](../../archive/visual-refresh/CP-002.md#us-2-ac-6)). Narrower windows switch to the bottom bar ([CP-002/BR-4](../../archive/visual-refresh/CP-002.md#br-4), [ARCH-002/D-4](../../archive/visual-refresh/ARCH-002.md#d-4)).
- **"Log out"** is only on Profile ([CP-002/US-2.AC-3](../../archive/visual-refresh/CP-002.md#us-2-ac-3), AC-4; [ARCH-002/D-5](../../archive/visual-refresh/ARCH-002.md#d-5)).
- **Where the wordmark appears** ([CP-002/US-8.AC-1](../../archive/visual-refresh/CP-002.md#us-8-ac-1)): at the top of the four screens before login (Log in, Sign up, Verify your email, Password reset), replacing the "Fitness tracker" heading of the login screen, and at the top of the web rail. The signed-in phone screens show no logo: their title takes the space.

<!-- from: UXD-007 §4 -->
- **"Get started"**, under the introduction, opens the app's login screen in the same tab. New users choose "Sign up" there.
- **"Privacy notice"** opens the notice; the contact address opens the mail program.
- The app has no link back to the home page.
- The page has no menu; phones and wide windows have the same controls.

## States

<!-- from: UXD-007 §5 -->
- **Loading and empty:** none; the page is complete without JavaScript. The space of a picture is reserved, so nothing moves when it arrives.
- **Error:** a picture that doesn't load leaves its frame with its text alternative.
- **Remembered login:** fiare.app opens the app; the home page is not drawn first and then replaced.
- **Session ended** ([US-4.AC-5](../../artifacts/public-home-page/CP-007.md#us-4-ac-5)): the login screen with the app's existing message, "Your session has expired. Please log in again."
- **Words:** the texts are today's `/about` texts, with "Get started" in place of "Open Fiare" and one short part, "Your account", in place of "Signing in with Google" (PM, 2026-12-28): "You can sign up with an email address, or continue with Google or Apple. From Google, Fiare takes only your email address and your Google user id, and uses them only to sign you in. Fiare doesn't sell your data and shows no ads. The privacy notice has the details." It keeps what Google's brand check needs ([US-6.AC-2](../../artifacts/public-home-page/CP-007.md#us-6-ac-2)), so it can't be cut further. The example table for the bench press goes, since a real picture shows the same. New are only the text alternatives:

| Picture | Text alternative |
|---|---|
| Workout | Logging a workout in Fiare: for each set of Lat Pulldown, the reps and weight of the previous workout stand next to the new ones. |
| Calendar | The calendar in Fiare: December 2026 with coloured dots on the training days, and the sets of the workout on 25 December. |
| Records | The records in Fiare: the best set for each exercise, such as Back Squat 5 × 105 kg. |

They are adapted to what the final pictures show.
