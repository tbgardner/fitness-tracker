# Roadmap

Features planned for later, highest priority first. Nothing here is approved work yet: each item becomes a Brief in
[`sdlc/`](sdlc/README.md) when it is picked up, and the Brief, not this list, then says what gets built. Reorder the list
to change the priorities; remove an item once its Brief is approved.

| # | Feature | Status |
|---|---|---|
| 1 | [Show an animation while the app is working](#1-show-an-animation-while-the-app-is-working) | Planned as BRF-008, after BRF-010 |
| 2 | [Show the workout on the lock screen](#2-show-the-workout-on-the-lock-screen) | Planned as BRF-009, after BRF-008 |
| 3 | [Show how long a workout, its exercises and its breaks took](#3-show-how-long-a-workout-its-exercises-and-its-breaks-took) | Idea |
| 4 | [Import workouts from a handwritten notebook with the camera](#4-import-workouts-from-a-handwritten-notebook-with-the-camera) | Idea |
| 5 | [Link to the apps in the stores from the home page](#5-link-to-the-apps-in-the-stores-from-the-home-page) | Idea, waits for the store launch |
| 6 | [Send feedback from the app](#6-send-feedback-from-the-app) | Idea |
| 7 | [Translate the app into Romanian](#7-translate-the-app-into-romanian) | Idea |
| 8 | [Push notifications](#8-push-notifications) | Idea |
| 9 | [Schedule workouts and get reminders](#9-schedule-workouts-and-get-reminders) | Idea |
| 10 | [Weekly and monthly recap](#10-weekly-and-monthly-recap) | Idea |
| 11 | [Leaderboards](#11-leaderboards) | Idea |

## 1. Show an animation while the app is working

Show something that moves whenever the user waits for the app, in the same way everywhere, on the web, Android and iOS.
Reported by Tibi for the login (2026-12-23), and for the Apple sign-in and saving a workout (2026-12-28), with the
question where else it is missing. Tibi put it right after the better
Log workout screen, BRF-010 (2026-12-29). The list below is from the app's code on 2026-12-28.

- **Nothing changes on screen:** logging out. The screen stays as it was, and "Log out" can still be pressed, until the
  server has answered.
- **Only words that stand still:** "Signing you in", after Apple and Google, also on the web's page of that name. BRF-007
  shows the same screen when the app starts with a remembered login.
- **Only a dimmed button:** "Log in", the Apple and Google buttons, sign up, verifying the email, sending a new code,
  resetting the password, accepting the privacy notice, creating an exercise, deleting a workout and deleting the account.
- **An empty space:** opening a saved workout, the list of exercises in the picker, the email in Profile, the previous
  performance of an exercise, and the start of the app, on the web also while the page downloads.
- **Easy to miss:** saving a workout. The card "Saving workout…" stands still; only the small ring in the day's cell turns.
- **Grey shapes that stand still:** the calendar, a day's sets and the PRs while they load.
- Not needed for the rest timer (BRF-006), whose changes count at once and are sent in the background, nor for the public
  home page (BRF-007), which is a plain page.
- Changes approved designs: loading has no spinner (UXD-002 §5), and "Signing you in" is a heading alone (UXD-004 §5).
- Questions for the Brief: what it looks like on a button, on a whole screen and on the grey shapes; whether it waits a
  moment before it appears, so that it doesn't flash when the answer is quick; and what is shown with reduced motion set
  on the device, where the ring of a save stands still today.

## 2. Show the workout on the lock screen

During a workout, show the current exercise, the set and the rest countdown on the phone's lock screen, so the user can
follow them without unlocking it (Tibi, 2026-12-28). Ranked high
because it builds on the rest timer of [BRF-006](sdlc/artifacts/rest-timer/BRF-006.md), which is built before it.

- On iPhone this is a [Live Activity](https://developer.apple.com/documentation/activitykit/displaying-live-data-with-live-activities),
  which also shows in the Dynamic Island on iPhones that have one. On Android 16 and later it is a
  [Live Update](https://developer.android.com/develop/ui/views/notifications/live-update), and on older versions a normal
  ongoing notification. The web app has nothing like it.
- Can work without a server: the phone draws the countdown itself. BRF-006 leaves it out, and its design keeps room
  for it.
- On iPhone it needs a part of its own in the app, written in Swift with Apple's widget tools, because the shared Compose
  screens can't be used there. The app supports iOS 16.0, and Live Activities need 16.1.
- Questions for the Brief: which buttons it has, such as skipping the rest or adding 15 seconds; what it shows when no rest
  is running, and when the rest timer is off; when it starts and ends, also for a workout that is left open; what it shows
  after a rest ends while the app isn't running; and whether the user can turn it off.

## 3. Show how long a workout, its exercises and its breaks took

When the user picks a day in the calendar, the workout's card also says how long the workout took, how long each exercise
took, and how much of it was breaks, measured or estimated (Tibi, 2027-01-01).

What the app saves today:

| Time | Saved? |
|---|---|
| Start of the workout | Yes, to the minute: when the new workout was opened, unless the user changed it |
| End of the workout | No, only when the workout was first saved (`createdAt`) |
| When each set was finished | Only with the rest timer on, since the rest timer came (BRF-006) |
| When a set or an exercise was started | No |
| The rests of the rest timer | No: a rest is only on the device while it runs, and how long it lasted is not kept |

What can be shown from that:

- **The whole workout:** from its start to its last finished set. Without set times, from its start to the moment it was
  saved, as an estimate, and only if the two are close enough to believe; a workout entered afterwards has no length.
- **Each exercise:** from the last set of the exercise before to its own last set. That includes the break before it, and for
  the first exercise the time from the start of the workout. It doesn't work as simply when exercises alternate.
- **The breaks:** only as an estimate. The time between two finished sets is the break plus the second set, so the time for
  lifting has to be taken off, for example a few seconds per rep.
- **Older workouts:** those from before the rest timer, or logged with it off, can only show the estimated length of the
  whole workout. Their exercises and breaks can't be worked out later.

Worth doing first, because no workout can get it afterwards: save when each set was finished with the rest timer off too.
The privacy notice says that this time is kept when the rest timer is used, so it has to change with it.

- Changes approved decisions: set times are only recorded with the rest timer on (CP-006/US-1), the calendar shows no times
  between sets (CP-006/US-7), and a saved workout says "3:20 since set 1" rather than "Rest 3:20", because the app doesn't
  know when a set was started (CP-006/Q-1).
- The card already loads the whole workout with its set times, so showing them needs no new request.
- Questions for the Brief: whether the real breaks are worth a tap at the start of each set, or an estimate is enough; how an
  estimate is marked as one; whether the length of each rest is saved too; what counts as a break when the user stops for
  very long; what happens to the times when a saved workout is edited; and whether the opened workout shows them as well.

## 4. Import workouts from a handwritten notebook with the camera

Photograph pages of a paper training notebook and turn them into logged workouts, so past training history comes into
the app without typing it in.

- Questions for the Brief: which platforms take the photo (Android, iOS, web), how the handwriting is read (on-device
  text recognition or a cloud service, and what that costs), how the user checks and corrects what was read before it is
  saved, and how exercises written in the notebook are matched to the app's exercises.

## 5. Link to the apps in the stores from the home page

Once the apps are published, link to them in the App Store and Google Play from the public home page at
https://fiare.app, so visitors can install them (Tibi, 2026-12-27). It completes the home
page of BRF-007, but it can only be done after the apps are launched.

- The home page is built first ([BRF-007](sdlc/artifacts/public-home-page/BRF-007.md)) and has no store links until then.
- Apple and Google each have their own badges, with rules for how they are used.
- Questions for whoever picks it up: whether the links also go on `/about`, and whether a visitor on a phone sees only the
  store of that phone.

## 6. Send feedback from the app

A "Send feedback" link in the app, for example in Profile, that lets people write to `contact@fiare.app` (agreed by Tibi,
2026-12-23). Today the app has no way to send feedback. Ranked here because it is small and helps most once people use
the app.

- `contact@fiare.app` already receives mail (BRF-002).
- Questions for the Brief: whether the link opens the user's email app or a form inside the app (more to build and run),
  what happens on a device without an email app, and whether the message is filled in with the app version and platform,
  which the user should see before sending.

## 7. Translate the app into Romanian

Show the app in Romanian as well as English (Tibi, 2026-12-28). Ranked here because the features after it add many new
texts, which are easier to write in both languages from the start.

- Decided by Tibi: Romanian and English for now, so other languages may follow.
- Changes an approved requirement: the UI is in English (CP-001/NFR-10).
- Today only the longer messages are in a text file that can be translated. The labels of buttons and fields and the
  names of the months are written in the code, and the UI tests find the controls by these labels.
- The names of the predefined exercises come from the catalogue, in English only, and the exercise search and the PRs show
  or use them. Custom exercises stay as the user typed them.
- Outside the app's screens: the home page, the privacy notice, the emails with codes, and the texts and screenshots in the
  stores.
- Questions for the Brief: whether the exercise names are translated, and whether the search then finds the English names
  too; whether the app follows the device's language or also has a setting; which of the texts outside the app are
  included, the privacy notice above all; whether deleting an account still asks for the word "DELETE"; and who checks the
  translations.

## 8. Push notifications

Let the server send notifications to the user's devices, as a shared base for the features that need it (Tibi,
2026-12-24). Today the app has no notifications of any kind.

- Who may need it: workout reminders (item 9), if the phone can't set them itself, and rest timer alerts on the web
  (BRF-006 leaves them out). The rest timer on Android and iOS can do without it. The leaderboard results (item 11) do need a server, and
  the recap (item 10) may. Pick this item up together with the first feature that really needs a server, so that it isn't
  built for nothing.
- Involves: Firebase Cloud Messaging for Android and Apple's push service for iOS, a place on the server for each user's
  devices, asking for permission, a way to turn notifications off, and a check of the privacy notice.
- Questions for the Brief: whether the web app gets them too (on an iPhone only after the user adds it to the Home
  Screen), which service sends them and what it costs, and what happens to a device's registration when the user logs out
  or deletes the account.

## 9. Schedule workouts and get reminders

Plan a workout for a coming day, with its exercises and sets, and get a push notification that reminds you of it (Tibi,
2026-12-23).

- New to the product: today a workout can't be dated in the future (CP-001/BR-10, US-4.AC-9), so a scheduled workout is
  either a kind of its own or changes that rule. It must not count towards the PRs or the previous performance.
- Decided by Tibi: a scheduled workout holds its planned exercises and sets, not only a date and time, and the
  notifications are reminders of scheduled workouts.
- Questions for scheduling: whether a planned set needs both reps and weight, whether a workout can repeat weekly or be
  planned from an earlier one (close to routines, which BRF-001 Q-8 left out), how the calendar tells it apart from a
  logged one, how the planned sets become the logged ones when the user trains, and what happens to one that is missed.
- Questions for the reminders: whether the phone can set them itself or a server has to send them (item 8), whether
  the web app gets them too, how long before the workout they come, and how the user turns them off.
- Builds on the unfinished workout and the calendar of BRF-005.

## 10. Weekly and monthly recap

A "wrapped" at the end of each week and month: a few screens that sum up the user's own training and new records, with a
notification when it is ready (Tibi, 2026-12-24). Kept apart from the leaderboards (item 11) because it uses only the
user's own data, so it works from the first user on and shows nothing to anyone else.

- What it could show, all from data the app already has: the number of workouts, the total volume (weight × reps, added
  up) and the volume per muscle group, the heaviest set, the new PRs, and the change from the week or month before. Every
  exercise already has a main muscle group, so "chest volume" needs no new data from the user.
- The recap itself doesn't need push notifications (item 8): it can be a screen that opens from the app. A notification
  that only says the recap is ready could perhaps be set by the phone; one with results in it, such as "3 new PRs this
  week", more likely needs a server.
- If leaderboards are built, the user's ranks become one more screen of the recap, and one notification covers both.
- Close to extras that the visual refresh left for a later Brief: the month's workout count and "muscle groups this
  week" (BRF-003 Q-2).
- Questions for the Brief: whether the month gets one too (Tibi's idea was the end of the week), and what happens when
  both end together; when a week ends, in the user's own time zone; whether the recap changes when a workout is added or
  edited afterwards; what someone who didn't train sees, and whether they are notified at all; whether earlier recaps can
  be opened again; whether it can be shared as an image; and how the user turns the notification off.

## 11. Leaderboards

Weekly and monthly rankings against other users, with a push notification at the end of the period, such as "You ranked
8th in bench press weight and 3rd in chest volume" (Tibi, 2026-12-24). Ranked last because a ranking means little until
enough people use the app, and because it builds on push notifications (item 8) and the recap (item 10).

- Changes an approved decision: each user sees only their own data (BRF-001 CAP-1), and social features, with
  leaderboards named, are out of scope (BRF-001 non-goals, CP-001).
- Privacy comes first: a leaderboard shows one user's training to others. Proposal, to settle in the Brief: nobody
  appears on one until they choose to join, and leaving, or deleting the account, removes them. The privacy notice, which
  today covers training data only for the user's own service, has to change before launch.
- Users have no public name: an account holds only an email, which must never be shown. Joining needs a nickname, with
  rules for offensive names, or the user sees only their own rank and nobody else's name.
- Weights are typed in by hand and only checked to be at most 1000 kg (CP-001/BR-4), so anyone can enter a winning
  number. The Brief has to say how much that matters and what is done about it, such as hiding unlikely values, letting
  users report an entry, or ranking only among friends.
- Absolute weight favours heavier people. Ranking relative to body weight, or in classes, is fairer, but the app doesn't
  store body weight or sex, and asking for them means more personal data.
- What is ranked: "bench press" is several exercises in the catalogue (barbell, incline, decline, dumbbell), so each
  ranking names one exercise or a defined group. Custom exercises can't be ranked by name, since they are visible only to
  the user who made them (CP-001/BR-6), though they could count towards a muscle group's volume.
- Workouts are stored per user and records are calculated when they are read, so ranking across users needs new stored
  totals on the server and a job that closes each period.
- Questions for the Brief: everyone or only friends; which rankings there are, and whether weight means the heaviest set
  or the PR's set score (CP-001/BR-1); whether an exercise's secondary muscle group counts towards volume; how many
  people a ranking needs before it is shown; when a period closes for users in different time zones, and whether workouts
  added or edited after that count; and which ranks are worth a notification, so that a low one doesn't discourage.
