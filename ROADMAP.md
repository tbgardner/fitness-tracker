# Roadmap

Features planned for later, highest priority first. Nothing here is approved work yet: each item becomes a Brief in
[`sdlc/`](sdlc/README.md) when it is picked up, and the Brief, not this list, then says what gets built. Reorder the list
to change the priorities; remove an item once its Brief is approved.

| # | Feature | Status |
|---|---|---|
| 1 | [Timed workouts with a rest timer](#1-timed-workouts-with-a-rest-timer) | Brief [BRF-006](sdlc/artifacts/rest-timer/BRF-006.md) in review |
| 2 | [Show the workout on the lock screen](#2-show-the-workout-on-the-lock-screen) | Idea, after item 1 |
| 3 | [Import workouts from a handwritten notebook with the camera](#3-import-workouts-from-a-handwritten-notebook-with-the-camera) | Idea |
| 4 | [Link to the apps in the stores from the home page](#4-link-to-the-apps-in-the-stores-from-the-home-page) | Idea, waits for the store launch |
| 5 | [Show progress while logging in](#5-show-progress-while-logging-in) | Idea |
| 6 | [Send feedback from the app](#6-send-feedback-from-the-app) | Idea |
| 7 | [Push notifications](#7-push-notifications) | Idea |
| 8 | [Schedule workouts and get reminders](#8-schedule-workouts-and-get-reminders) | Idea |
| 9 | [Weekly and monthly recap](#9-weekly-and-monthly-recap) | Idea |
| 10 | [Leaderboards](#10-leaderboards) | Idea |

## 1. Timed workouts with a rest timer

Time the rest between sets while logging a workout, and tell the user when it is over (Tibi, 2026-12-24, "quite
important"). Ranked first because it helps in every workout.

- Tibi's idea: the user sets the rest time when starting the workout, beginning at 1 minute and changed in steps of
  15 seconds up or down. Each time a set is logged, the app records the time and starts a new countdown. At zero it
  notifies the user: with a flashing animation on the screen when the app is open, and possibly with a notification when
  it isn't.
- What starts the countdown, as Tibi would like it: no "Done" button. Ideally the rest starts by itself once a set has
  both its reps and its weight; the other option is a "Start pause" button. This is new to the product: a set has no
  "logged" moment today, since sets are typed into fields and the whole workout is saved at the end. Adding the next set
  automatically, as the app does since BRF-005, could happen at the same moment.
- Proposals for starting it by itself, to settle in the Brief: wait until the user leaves the field or closes the
  keyboard, so that the "1" on the way to "12" doesn't start it; don't restart it when an earlier set is edited; and
  give the running countdown restart and skip controls, which also cover what a "Start pause" button would do.
- A set holds only reps and weight today, so recording its time adds to the data and the API.
- The rest timer doesn't have to wait for push notifications (item 7) on Android and iOS: the phone can schedule the
  notification itself when the countdown starts, without a server or a connection. It needs the user's permission. On
  Android, an alert that is exact to the second may need one more permission
  ([exact alarms](https://developer.android.com/about/versions/14/changes/schedule-exact-alarms)).
- The web app can't schedule a notification ahead
  ([Chrome ended that work](https://developer.chrome.com/docs/web-platform/notification-triggers)), so when it is in the
  background the alert may come late or not at all. The on-screen countdown and flash work there.
- The flash must stay within the product's accessibility level (CP-001/NFR-7, WCAG 2.1 AA): no more than three flashes a
  second, unless they are small or faint.
- Questions for the Brief: the shortest and longest rest; whether the rest time can change during the workout or per
  exercise, and is remembered for the next one; whether the user can pause or extend a countdown; whether timing is
  optional; whether sound or vibration goes with the flash; whether the recorded time is only when the set was logged or
  also how long the rest took, and where it is shown; and that no countdown starts between drop sets or when a
  past workout is entered or edited.

## 2. Show the workout on the lock screen

During a workout, show the current exercise, the set and the rest countdown on the phone's lock screen, so the user can
follow them without unlocking it (Tibi, 2026-12-28). Ranked right after the rest timer (item 1), which it builds on.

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

## 3. Import workouts from a handwritten notebook with the camera

Photograph pages of a paper training notebook and turn them into logged workouts, so past training history comes into
the app without typing it in.

- Questions for the Brief: which platforms take the photo (Android, iOS, web), how the handwriting is read (on-device
  text recognition or a cloud service, and what that costs), how the user checks and corrects what was read before it is
  saved, and how exercises written in the notebook are matched to the app's exercises.

## 4. Link to the apps in the stores from the home page

Once the apps are published, link to them in the App Store and Google Play from the public home page at
https://fiare.app, so visitors can install them (Tibi, 2026-12-27). It completes the home
page of BRF-007, but it can only be done after the apps are launched.

- The home page is built first ([BRF-007](sdlc/artifacts/public-home-page/BRF-007.md)) and has no store links until then.
- Apple and Google each have their own badges, with rules for how they are used.
- Questions for whoever picks it up: whether the links also go on `/about`, and whether a visitor on a phone sees only the
  store of that phone.

## 5. Show progress while logging in

Show that the app is working while it waits for the login request, on mobile web, Android and iOS (reported by Tibi,
2026-12-23). Today the "Log in" button only dims until the answer arrives, which doesn't read as loading.

- Questions for the Brief: what the progress looks like (the visual refresh's loading state, UXD-002 §5, is grey shapes
  without a spinner, meant for content rather than a button), and whether the other account screens that wait the same
  way (sign up, verify your email, password reset) get it too.
- Related: the Apple and Google buttons wait for an answer too.

## 6. Send feedback from the app

A "Send feedback" link in the app, for example in Profile, that lets people write to `contact@fiare.app` (agreed by Tibi,
2026-12-23). Today the app has no way to send feedback. Ranked here because it is small and helps most once people use
the app.

- `contact@fiare.app` already receives mail (BRF-002).
- Questions for the Brief: whether the link opens the user's email app or a form inside the app (more to build and run),
  what happens on a device without an email app, and whether the message is filled in with the app version and platform,
  which the user should see before sending.

## 7. Push notifications

Let the server send notifications to the user's devices, as a shared base for the features that need it (Tibi,
2026-12-24). Today the app has no notifications of any kind.

- Who may need it: workout reminders (item 8), if the phone can't set them itself, and rest timer alerts on the web
  (item 1). The rest timer on Android and iOS can do without it. The leaderboard results (item 10) do need a server, and
  the recap (item 9) may. Pick this item up together with the first feature that really needs a server, so that it isn't
  built for nothing.
- Involves: Firebase Cloud Messaging for Android and Apple's push service for iOS, a place on the server for each user's
  devices, asking for permission, a way to turn notifications off, and a check of the privacy notice.
- Questions for the Brief: whether the web app gets them too (on an iPhone only after the user adds it to the Home
  Screen), which service sends them and what it costs, and what happens to a device's registration when the user logs out
  or deletes the account.

## 8. Schedule workouts and get reminders

Plan a workout for a coming day, with its exercises and sets, and get a push notification that reminds you of it (Tibi,
2026-12-23).

- New to the product: today a workout can't be dated in the future (CP-001/BR-10, US-4.AC-9), so a scheduled workout is
  either a kind of its own or changes that rule. It must not count towards the PRs or the previous performance.
- Decided by Tibi: a scheduled workout holds its planned exercises and sets, not only a date and time, and the
  notifications are reminders of scheduled workouts.
- Questions for scheduling: whether a planned set needs both reps and weight, whether a workout can repeat weekly or be
  planned from an earlier one (close to routines, which BRF-001 Q-8 left out), how the calendar tells it apart from a
  logged one, how the planned sets become the logged ones when the user trains, and what happens to one that is missed.
- Questions for the reminders: whether the phone can set them itself or a server has to send them (item 7), whether
  the web app gets them too, how long before the workout they come, and how the user turns them off.
- Builds on the unfinished workout and the calendar of BRF-005.

## 9. Weekly and monthly recap

A "wrapped" at the end of each week and month: a few screens that sum up the user's own training and new records, with a
notification when it is ready (Tibi, 2026-12-24). Kept apart from the leaderboards (item 10) because it uses only the
user's own data, so it works from the first user on and shows nothing to anyone else.

- What it could show, all from data the app already has: the number of workouts, the total volume (weight × reps, added
  up) and the volume per muscle group, the heaviest set, the new PRs, and the change from the week or month before. Every
  exercise already has a main muscle group, so "chest volume" needs no new data from the user.
- The recap itself doesn't need push notifications (item 7): it can be a screen that opens from the app. A notification
  that only says the recap is ready could perhaps be set by the phone; one with results in it, such as "3 new PRs this
  week", more likely needs a server.
- If leaderboards are built, the user's ranks become one more screen of the recap, and one notification covers both.
- Close to extras that the visual refresh left for a later Brief: the month's workout count and "muscle groups this
  week" (BRF-003 Q-2).
- Questions for the Brief: whether the month gets one too (Tibi's idea was the end of the week), and what happens when
  both end together; when a week ends, in the user's own time zone; whether the recap changes when a workout is added or
  edited afterwards; what someone who didn't train sees, and whether they are notified at all; whether earlier recaps can
  be opened again; whether it can be shared as an image; and how the user turns the notification off.

## 10. Leaderboards

Weekly and monthly rankings against other users, with a push notification at the end of the period, such as "You ranked
8th in bench press weight and 3rd in chest volume" (Tibi, 2026-12-24). Ranked last because a ranking means little until
enough people use the app, and because it builds on push notifications (item 7) and the recap (item 9).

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
