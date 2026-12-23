# Roadmap

Features planned for later, highest priority first. Nothing here is approved work yet: each item becomes a Brief in
[`sdlc/`](sdlc/README.md) when it is picked up, and the Brief, not this list, then says what gets built. Reorder the list
to change the priorities; remove an item once its Brief is approved.

| # | Feature | Status |
|---|---|---|
| 1 | [Custom domain for the web app](#1-custom-domain-for-the-web-app) | Brief [BRF-002](sdlc/artifacts/custom-domain/BRF-002.md) in draft |
| 2 | [Keep a workout that isn't saved yet](#2-keep-a-workout-that-isnt-saved-yet) | Idea |
| 3 | [Import workouts from a handwritten notebook with the camera](#3-import-workouts-from-a-handwritten-notebook-with-the-camera) | Idea |
| 4 | [Improve workout logging and the calendar](#4-improve-workout-logging-and-the-calendar) | Idea |
| 5 | [Show progress while logging in](#5-show-progress-while-logging-in) | Idea |
| 6 | [Send feedback from the app](#6-send-feedback-from-the-app) | Idea |
| 7 | [Schedule workouts and get reminders](#7-schedule-workouts-and-get-reminders) | Idea |

## 1. Custom domain for the web app

Serve the web app at the product's own domain instead of its CloudFront address (`*.cloudfront.net`), so there is an
address worth sharing and bookmarking.

- Already planned as BRF-002, the "own domain" Brief ([constitution Q-1](sdlc/constitution.md#q-1)).
- A domain also unlocks a named sender ("Fiare") for the account emails through Amazon SES, which was deferred to
  BRF-002 (ARCH-002 Q-1).
- Involves: buying or choosing the domain, a certificate and DNS for CloudFront, the Cognito and API settings that name
  the web app's address, and the privacy notice at `/privacy`.

## 2. Keep a workout that isn't saved yet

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
- Related: showing progress while a workout is saved, in item 4.

## 3. Import workouts from a handwritten notebook with the camera

Photograph pages of a paper training notebook and turn them into logged workouts, so past training history comes into
the app without typing it in.

- Questions for the Brief: which platforms take the photo (Android, iOS, web), how the handwriting is read (on-device
  text recognition or a cloud service, and what that costs), how the user checks and corrects what was read before it is
  saved, and how exercises written in the notebook are matched to the app's exercises.

## 4. Improve workout logging and the calendar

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

## 5. Show progress while logging in

Show that the app is working while it waits for the login request, on mobile web, Android and iOS (reported by Tibi,
2026-12-23). Today the "Log in" button only dims until the answer arrives, which doesn't read as loading.

- Questions for the Brief: what the progress looks like (the visual refresh's loading state, UXD-002 §5, is grey shapes
  without a spinner, meant for content rather than a button), and whether the other account screens that wait the same
  way (sign up, verify your email, password reset) get it too.

## 6. Send feedback from the app

A "Send feedback" link in the app, for example in Profile, that lets people write to `contact@fiare.app` (agreed by Tibi,
2026-12-23). Today the app has no way to send feedback. Ranked here because it is small and helps most once people use
the app.

- Needs `contact@fiare.app` to receive mail first, which is milestone 3 of item 1 (PLAN-003/MS-3).
- Questions for the Brief: whether the link opens the user's email app or a form inside the app (more to build and run),
  what happens on a device without an email app, and whether the message is filled in with the app version and platform,
  which the user should see before sending.

## 7. Schedule workouts and get reminders

Plan a workout for a coming day, with its exercises and sets, and get a push notification that reminds you of it (Tibi,
2026-12-23).

- New to the product: today a workout can't be dated in the future (CP-001/BR-10, US-4.AC-9), so a scheduled workout is
  either a kind of its own or changes that rule. It must not count towards the PRs or the previous performance.
- Decided by Tibi: a scheduled workout holds its planned exercises and sets, not only a date and time, and the
  notifications are reminders of scheduled workouts.
- Questions for scheduling: whether a planned set needs both reps and weight, whether a workout can repeat weekly or be
  planned from an earlier one (close to routines, which BRF-001 Q-8 left out), how the calendar tells it apart from a
  logged one, how the planned sets become the logged ones when the user trains, and what happens to one that is missed.
- Questions for the reminders: whether the phone can set them itself or a server has to send them (more to build and
  run), whether the web app gets them too, how long before the workout they come, and how the user turns them off.
- Related: the unfinished workout of item 2 and the calendar changes of item 4, which are better settled first.
