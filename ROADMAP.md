# Roadmap

Features planned for later, highest priority first. Nothing here is approved work yet: each item becomes a Brief in
[`sdlc/`](sdlc/README.md) when it is picked up, and the Brief, not this list, then says what gets built. Reorder the list
to change the priorities; remove an item once its Brief is approved.

| # | Feature | Status |
|---|---|---|
| 1 | [Custom domain for the web app](#1-custom-domain-for-the-web-app) | Brief [BRF-002](sdlc/artifacts/custom-domain/BRF-002.md) in draft |
| 2 | [Sign in with Apple and Google](#2-sign-in-with-apple-and-google) | Brief [BRF-004](sdlc/artifacts/social-sign-in/BRF-004.md) in review |
| 3 | [Keep a workout that isn't saved yet](#3-keep-a-workout-that-isnt-saved-yet) | Part of Brief [BRF-005](sdlc/artifacts/logging-and-calendar/BRF-005.md) approved |
| 4 | [Timed workouts with a rest timer](#4-timed-workouts-with-a-rest-timer) | Idea |
| 5 | [Import workouts from a handwritten notebook with the camera](#5-import-workouts-from-a-handwritten-notebook-with-the-camera) | Idea |
| 6 | [Improve workout logging and the calendar](#6-improve-workout-logging-and-the-calendar) | Brief [BRF-005](sdlc/artifacts/logging-and-calendar/BRF-005.md) approved |
| 7 | [Public home page at fiare.app](#7-public-home-page-at-fiareapp) | Idea |
| 8 | [Show progress while logging in](#8-show-progress-while-logging-in) | Idea |
| 9 | [Send feedback from the app](#9-send-feedback-from-the-app) | Idea |
| 10 | [Push notifications](#10-push-notifications) | Idea |
| 11 | [Schedule workouts and get reminders](#11-schedule-workouts-and-get-reminders) | Idea |
| 12 | [Weekly and monthly recap](#12-weekly-and-monthly-recap) | Idea |
| 13 | [Leaderboards](#13-leaderboards) | Idea |

## 1. Custom domain for the web app

Serve the web app at the product's own domain, https://fiare.app, instead of the address AWS generated for it, so there
is an address worth sharing and bookmarking.

- Already planned as BRF-002, the "own domain" Brief ([constitution Q-1](sdlc/constitution.md#q-1)).
- A domain also unlocks a named sender ("Fiare") for the account emails through Amazon SES, which was deferred to
  BRF-002 (ARCH-002 Q-1).
- Involves: buying or choosing the domain, a certificate and DNS for CloudFront, the Cognito and API settings that name
  the web app's address, and the privacy notice at `/privacy`.

## 2. Sign in with Apple and Google

Let people create an account and log in with their Apple or Google account, on Android, iOS and web, because an email
and a password "feel like last century" (Tibi, 2026-12-24). Prioritised by Tibi the same day, so it is next after item 1.
Best done before the apps are launched, while there are few password accounts to match up.

- Decided by Tibi: email and password stays, so existing accounts keep working. New users can sign up with Apple or
  Google if they want to; it is a choice, not a requirement.
- Changes an approved decision: email and password is the only sign-in method today, and social sign-in is out of scope
  (CP-001 Q-1).
- Offer both on iOS: an app with Google sign-in must also offer a login service that lets people keep their email private
  ([App Review guideline 4.8](https://developer.apple.com/app-store/review/guidelines/#login-services)), which Sign in
  with Apple does.
- Cognito supports both on the Lite plan the app uses, at the
  [same price](https://aws.amazon.com/cognito/pricing/) as password users. Its
  [standard way](https://docs.aws.amazon.com/cognito/latest/developerguide/tutorial-create-user-pool-social-idp.html)
  goes through a web page on a Cognito domain, while the app now calls Cognito directly from its own screens (ARCH-001
  D-11), so this is new sign-in code on every platform.
- Involves: the sign-in setup in the Apple developer account and in Google Cloud, a Cognito domain, and a check of the
  privacy notice.
- Accepting the privacy notice needs a new place: sign-up is rejected without the accepted version (ARCH-001 D-7), and
  Apple and Google don't send one.
- Deleting an account also changes: the user confirms by typing their email (CP-001/US-3.AC-2), which someone who hid it
  with Apple may not know, and Apple asks apps to
  [revoke its sign-in](https://developer.apple.com/support/offering-account-deletion-in-your-app/) on deletion.
- Emails to a hidden Apple address bounce unless the sending domain is
  [registered with Apple](https://developer.apple.com/help/account/capabilities/configure-private-email-relay-service/).
- Questions for the Brief: what happens when someone with a password account signs in with Apple or Google using the same
  email (one account with their workouts, or a second, empty one), where joining them is safe only if both sides have
  verified the email; whether the sign-in uses the phone's own Apple and Google dialogs or the web page; and how the
  login and sign-up screens show the three ways, with Apple and Google first or email first.
- Related: showing progress while logging in (item 8), which changes the same screens.

## 3. Keep a workout that isn't saved yet

Leaving a workout without pressing "Save workout" loses everything entered, with no warning (reported by Tibi,
2026-12-23). Ranked high because it loses the user's data in the middle of training.

- Today what is entered is kept only in memory while the screen is open, on every platform; choosing another screen in
  the navigation drops it. Changes to a saved workout are lost the same way.
- No approved criterion covers leaving the screen: there is no draft and no warning. CP-001/US-4.AC-7 keeps what was
  entered only when a save fails.
- Tibi's idea, to settle in the Brief: save progressively, as exercises and sets are added.
- Questions for the Brief: whether the unfinished workout is kept on the device (survives leaving, but stays on that
  device) or on the server (also needs a "not finished" state, so that it doesn't show in the calendar and the PRs too
  early, and a connection, since the app is online-only); how the user returns to it or discards it; and whether
  "Save workout" stays as the step that finishes it.
- Related: showing progress while a workout is saved, in item 6.

## 4. Timed workouts with a rest timer

Time the rest between sets while logging a workout, and tell the user when it is over (Tibi, 2026-12-24, "quite
important"). Ranked right after item 3 because it helps in every workout, and because both change what happens while a
workout is in progress.

- Tibi's idea: the user sets the rest time when starting the workout, beginning at 1 minute and changed in steps of
  15 seconds up or down. Each time a set is logged, the app records the time and starts a new countdown. At zero it
  notifies the user: with a flashing animation on the screen when the app is open, and possibly with a notification when
  it isn't.
- What starts the countdown, as Tibi would like it: no "Done" button. Ideally the rest starts by itself once a set has
  both its reps and its weight; the other option is a "Start pause" button. This is new to the product: a set has no
  "logged" moment today, since sets are typed into fields and the whole workout is saved at the end. Adding the next set
  automatically (item 6) could happen at the same moment.
- Proposals for starting it by itself, to settle in the Brief: wait until the user leaves the field or closes the
  keyboard, so that the "1" on the way to "12" doesn't start it; don't restart it when an earlier set is edited; and
  give the running countdown restart and skip controls, which also cover what a "Start pause" button would do.
- A set holds only reps and weight today, so recording its time adds to the data and the API.
- The rest timer doesn't have to wait for push notifications (item 10) on Android and iOS: the phone can schedule the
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
  also how long the rest took, and where it is shown; and that no countdown starts between drop sets (item 6) or when a
  past workout is entered or edited.

## 5. Import workouts from a handwritten notebook with the camera

Photograph pages of a paper training notebook and turn them into logged workouts, so past training history comes into
the app without typing it in.

- Questions for the Brief: which platforms take the photo (Android, iOS, web), how the handwriting is read (on-device
  text recognition or a cloud service, and what that costs), how the user checks and corrects what was read before it is
  saved, and how exercises written in the notebook are matched to the app's exercises.

## 6. Improve workout logging and the calendar

Make logging a workout quicker and clearer, and redesign the calendar and the add-workout screens, on every platform
(the screens are shared Compose UI, so most changes land on Android, iOS and web together). Collected from Tibi's own
use of the app (2026-12-21 and 2026-12-23) and bundled with the earlier web redesign idea, since they change the same screens.

Exercises:

- Add regular (bodyweight) pull-ups to the exercise list. Question for the Brief: the catalogue holds only exercises
  with external weight because a set needs weight > 0 (CP-001/BR-4, BRF-001 Q-9), so this means deciding how a
  bodyweight set is logged (no weight, body weight, or added weight that may be 0) and whether other bodyweight
  exercises (chin-ups, dips, push-ups) come with it.
- Redesign the exercise list as cards, each showing the movement or the muscles it works, instead of the current plain
  list. Question for the Brief: an illustration of the movement, a muscle map, or both, and where the images come from.

Logging sets:

- Add the next set automatically once the previous set's data is filled in, instead of tapping "Add set" each time.
- Give buttons icons so they read as buttons, starting with a plus icon on "Add set" and "Add exercise".
- Show progress while a workout is saved: go back to the calendar straight away and show a spinner on the workout's day
  until the save finishes. Question for the Brief: what the user sees and can do if the save then fails.
- Support drop sets: a set continued without rest at a lower weight, once or more (requested by a friend of Tibi's who
  tried the app, 2026-12-23). Tibi's idea, to settle in the Brief: log each drop as its own set and link it to the set
  before with a button. Each drop then keeps its own reps and weight and can count towards the PR like any set
  (CP-001/BR-2); only the link is new in the data and the API. Questions for the Brief: how linked sets look while
  logging and in a saved workout, and what happens to the link when one of them is deleted.

Calendar:

- Show the month and year (for example "December 2026") between the month arrows, instead of "Previous month" and
  "Next month" labels.
- Move the "Log workout" button from the top of the calendar to the bottom, and stop showing two "Log workout" buttons
  once a date is selected.
- Show each exercise's sets (reps and weight) when a day is selected, not only the exercise names. The wide web layout's
  day panel already does; mobile web and the apps don't, as approved (CP-001/US-8.AC-4 asks only for the exercises), so
  this changes that criterion. The API already returns the sets.
- On web, use a desktop-sized window for the calendar and the add-workout screen rather than the phone layout.

Builds on the current calendar and workout logging, and on the visual refresh (BRF-003, archived).

## 7. Public home page at fiare.app

Show visitors at https://fiare.app what the app does before they log in, instead of a login screen, while people who are
logged in still land straight in the app (Tibi, 2026-12-27). Ranked after item 6 because the same page has its own
address, `/about`, for now, so this improves the first look and nothing waits for it.

- Builds on the page at `/about`, made for Google's check of the sign-in: a static page without a login. Its text and
  design can be reused. It must keep saying what the app takes from a Google account and linking the privacy notice, and
  `/about` must keep working for as long as Google's branding settings name it.
- The web app is served at the root address today, so the Brief has to choose between giving the app its own address,
  such as `/app`, and keeping one address that shows the page or the app depending on whether the visitor is logged in.
- An own address for the app also changes the address Apple and Google sign-in returns to, which is the root on the web
  (`webRedirectUrl`), the page that starts the sign-in (`web/sign-in/`), and the tests that open the app at the root.
- The web app keeps a login only for the browser tab (ARCH-001 D-11), so someone who opens fiare.app in a new tab
  counts as logged out and would see the home page each time. Questions for the Brief: whether that is fine with a clear
  "Log in" button, or whether the web app should remember the login for longer, which is a security decision of its own.
- More questions for the Brief: what happens to bookmarks of fiare.app that people use to open the app; whether the page
  links to the App Store and Google Play once the apps are launched; and whether `/about` then stays or leads to the
  home page, after Google's settings are changed.

## 8. Show progress while logging in

Show that the app is working while it waits for the login request, on mobile web, Android and iOS (reported by Tibi,
2026-12-23). Today the "Log in" button only dims until the answer arrives, which doesn't read as loading.

- Questions for the Brief: what the progress looks like (the visual refresh's loading state, UXD-002 §5, is grey shapes
  without a spinner, meant for content rather than a button), and whether the other account screens that wait the same
  way (sign up, verify your email, password reset) get it too.
- Related: the Apple and Google buttons of item 2 wait for an answer too.

## 9. Send feedback from the app

A "Send feedback" link in the app, for example in Profile, that lets people write to `contact@fiare.app` (agreed by Tibi,
2026-12-23). Today the app has no way to send feedback. Ranked here because it is small and helps most once people use
the app.

- Needs `contact@fiare.app` to receive mail first, which is milestone 3 of item 1 (PLAN-003/MS-3).
- Questions for the Brief: whether the link opens the user's email app or a form inside the app (more to build and run),
  what happens on a device without an email app, and whether the message is filled in with the app version and platform,
  which the user should see before sending.

## 10. Push notifications

Let the server send notifications to the user's devices, as a shared base for the features that need it (Tibi,
2026-12-24). Today the app has no notifications of any kind.

- Who may need it: workout reminders (item 11), if the phone can't set them itself, and rest timer alerts on the web
  (item 4). The rest timer on Android and iOS can do without it. The leaderboard results (item 13) do need a server, and
  the recap (item 12) may. Pick this item up together with the first feature that really needs a server, so that it isn't
  built for nothing.
- Involves: Firebase Cloud Messaging for Android and Apple's push service for iOS, a place on the server for each user's
  devices, asking for permission, a way to turn notifications off, and a check of the privacy notice.
- Questions for the Brief: whether the web app gets them too (on an iPhone only after the user adds it to the Home
  Screen), which service sends them and what it costs, and what happens to a device's registration when the user logs out
  or deletes the account.

## 11. Schedule workouts and get reminders

Plan a workout for a coming day, with its exercises and sets, and get a push notification that reminds you of it (Tibi,
2026-12-23).

- New to the product: today a workout can't be dated in the future (CP-001/BR-10, US-4.AC-9), so a scheduled workout is
  either a kind of its own or changes that rule. It must not count towards the PRs or the previous performance.
- Decided by Tibi: a scheduled workout holds its planned exercises and sets, not only a date and time, and the
  notifications are reminders of scheduled workouts.
- Questions for scheduling: whether a planned set needs both reps and weight, whether a workout can repeat weekly or be
  planned from an earlier one (close to routines, which BRF-001 Q-8 left out), how the calendar tells it apart from a
  logged one, how the planned sets become the logged ones when the user trains, and what happens to one that is missed.
- Questions for the reminders: whether the phone can set them itself or a server has to send them (item 10), whether
  the web app gets them too, how long before the workout they come, and how the user turns them off.
- Related: the unfinished workout of item 3 and the calendar changes of item 6, which are better settled first.

## 12. Weekly and monthly recap

A "wrapped" at the end of each week and month: a few screens that sum up the user's own training and new records, with a
notification when it is ready (Tibi, 2026-12-24). Kept apart from the leaderboards (item 13) because it uses only the
user's own data, so it works from the first user on and shows nothing to anyone else.

- What it could show, all from data the app already has: the number of workouts, the total volume (weight × reps, added
  up) and the volume per muscle group, the heaviest set, the new PRs, and the change from the week or month before. Every
  exercise already has a main muscle group, so "chest volume" needs no new data from the user.
- The recap itself doesn't need push notifications (item 10): it can be a screen that opens from the app. A notification
  that only says the recap is ready could perhaps be set by the phone; one with results in it, such as "3 new PRs this
  week", more likely needs a server.
- If leaderboards are built, the user's ranks become one more screen of the recap, and one notification covers both.
- Close to extras that the visual refresh left for a later Brief: the month's workout count and "muscle groups this
  week" (BRF-003 Q-2).
- Questions for the Brief: whether the month gets one too (Tibi's idea was the end of the week), and what happens when
  both end together; when a week ends, in the user's own time zone; whether the recap changes when a workout is added or
  edited afterwards; what someone who didn't train sees, and whether they are notified at all; whether earlier recaps can
  be opened again; whether it can be shared as an image; and how the user turns the notification off.

## 13. Leaderboards

Weekly and monthly rankings against other users, with a push notification at the end of the period, such as "You ranked
8th in bench press weight and 3rd in chest volume" (Tibi, 2026-12-24). Ranked last because a ranking means little until
enough people use the app, and because it builds on push notifications (item 10) and the recap (item 12).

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
