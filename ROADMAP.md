# Roadmap

Features planned for later, highest priority first. Nothing here is approved work yet: each item becomes a Brief in
[`sdlc/`](sdlc/README.md) when it is picked up, and the Brief, not this list, then says what gets built. Reorder the list
to change the priorities; remove an item once its Brief is approved.

| # | Feature | Status |
|---|---|---|
| 1 | [Improve the Log workout screen](#1-improve-the-log-workout-screen) | Idea, after BRF-006 |
| 2 | [Show an animation while the app is working](#2-show-an-animation-while-the-app-is-working) | Idea |
| 3 | [Show the workout on the lock screen](#3-show-the-workout-on-the-lock-screen) | Idea, after BRF-006 |
| 4 | [Remove an exercise while logging a workout](#4-remove-an-exercise-while-logging-a-workout) | Being built in BRF-006 (PLAN-006/TASK-23) |
| 5 | [Import workouts from a handwritten notebook with the camera](#5-import-workouts-from-a-handwritten-notebook-with-the-camera) | Idea |
| 6 | [Link to the apps in the stores from the home page](#6-link-to-the-apps-in-the-stores-from-the-home-page) | Idea, waits for the store launch |
| 7 | [Send feedback from the app](#7-send-feedback-from-the-app) | Idea |
| 8 | [Translate the app into Romanian](#8-translate-the-app-into-romanian) | Idea |
| 9 | [Push notifications](#9-push-notifications) | Idea |
| 10 | [Schedule workouts and get reminders](#10-schedule-workouts-and-get-reminders) | Idea |
| 11 | [Weekly and monthly recap](#11-weekly-and-monthly-recap) | Idea |
| 12 | [Leaderboards](#12-leaderboards) | Idea |

## 1. Improve the Log workout screen

Make logging a workout quick and comfortable on a phone. It is one of the app's main features, so it is worth getting right
(Tibi, 2026-12-29, with screenshots of a saved workout opened on an iPhone). A new workout uses the same screen. Ranked first
by Tibi, before the animations.

What Tibi reported, and what the code says about it:

- **The navigation bar stands above the keyboard.** This screen doesn't need it, and it takes height where there is least.
  Together with the bar of "Save workout" it takes about a fifth of the space above the keyboard.
- **There is no way back on the screen.** The only way out without saving is to tap "Calendar" in the navigation bar, and the
  app doesn't handle Android's back button here either. Tibi suggests a bar at the top with a back button. The workout is
  kept when the user leaves (UXD-005 §4), so going back needs no question.
- **Too many buttons are words.** "Remove Barbell Bench Press set 2" stands on a line of its own under every set and takes
  more than half of the set's height. Tibi wants a delete button with an icon, next to the set.
- **"Remove Barbell Bench Press" at the top of the card.** It takes the exercise out of the workout (CP-001/US-10.AC-1).
  That has to stay possible, but not in such a prominent place.
- **"Add set" is hard to reach.** It stands under all the sets, those of the previous workout included, so the user has to
  scroll to it. The next set appears by itself once the last one is filled in and left (CP-005/US-2), but the screen doesn't
  scroll to it.

Also seen in the screenshots:

- After a field is tapped, the screen can be pushed up too far on an iPhone: the content runs under the status bar, and a gap
  is left between the navigation bar and the keyboard. Probably both iOS and the app make room for the keyboard; to be
  confirmed on an iPhone.
- The numbers stand at the top of their boxes instead of the middle.
- The date of the previous workout breaks over two lines, because it only gets the width of the "Previous" column, and it has
  an empty space under it, kept for the longer "First time logging this exercise".

For the Brief:

- BRF-006 changes this screen first: it shows the same long "Remove" buttons in a new workout too (PLAN-006/TASK-23), a rest
  time next to each exercise's name, a row for the running rest, and a bar for it above "Save workout" or the keyboard. The
  new design has to make room for all of them. The animations (item 2) come after it and touch this screen too.
- Changes approved designs: "Save workout" in a bar at the bottom (UXD-002 §3), and the layout of the workout screen
  (UXD-005 §3).
- Screen readers and the tests find the buttons by their names, so an icon keeps the full name.
- Questions: where "Save workout" goes, for example into the top bar; where "Drop" and the delete button fit in a row on a
  phone 360 dp wide; whether removing a set or an exercise can be undone; where removing an exercise moves to; how "Add set"
  stays in reach while typing; whether the keyboard gets a "next" button to go from field to field; and whether the wide web
  layout changes too.

## 2. Show an animation while the app is working

Show something that moves whenever the user waits for the app, in the same way everywhere, on the web, Android and iOS.
Reported by Tibi for the login (2026-12-23), and for the Apple sign-in and saving a workout (2026-12-28), with the
question where else it is missing. Tibi put it right after the Log workout
screen (2026-12-29). The list below is from the app's code on 2026-12-28.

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

## 3. Show the workout on the lock screen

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

## 4. Remove an exercise while logging a workout

Let the user take an exercise out of a workout that isn't saved yet (user feedback, passed on by Tibi, 2026-12-28).
Ranked here because it is small and the missing button can cost a user a whole workout's entries.

- Today only a saved workout has this: opened from the calendar, each exercise has a "Remove" button, and so does each set
  (CP-001/US-10.AC-1). The screen for a new workout has neither.
- So an exercise added by mistake is in the way: the workout can't be saved while an exercise has no sets
  (CP-001/US-4.AC-5). The user has to discard the whole workout, or enter a made-up set, save, and remove the exercise
  afterwards.
- A set entered by mistake can be emptied, and is then left out when saving (CP-005/BR-3), so removing sets is less
  urgent.
- Likely small: the code that removes exercises and sets exists, and is only switched off for a new workout.
- Questions for the Brief: whether sets get the button too; whether removing an exercise that already has sets asks first
  or can be undone; and what happens to a running rest timer (BRF-006) when its exercise is removed.

## 5. Import workouts from a handwritten notebook with the camera

Photograph pages of a paper training notebook and turn them into logged workouts, so past training history comes into
the app without typing it in.

- Questions for the Brief: which platforms take the photo (Android, iOS, web), how the handwriting is read (on-device
  text recognition or a cloud service, and what that costs), how the user checks and corrects what was read before it is
  saved, and how exercises written in the notebook are matched to the app's exercises.

## 6. Link to the apps in the stores from the home page

Once the apps are published, link to them in the App Store and Google Play from the public home page at
https://fiare.app, so visitors can install them (Tibi, 2026-12-27). It completes the home
page of BRF-007, but it can only be done after the apps are launched.

- The home page is built first ([BRF-007](sdlc/artifacts/public-home-page/BRF-007.md)) and has no store links until then.
- Apple and Google each have their own badges, with rules for how they are used.
- Questions for whoever picks it up: whether the links also go on `/about`, and whether a visitor on a phone sees only the
  store of that phone.

## 7. Send feedback from the app

A "Send feedback" link in the app, for example in Profile, that lets people write to `contact@fiare.app` (agreed by Tibi,
2026-12-23). Today the app has no way to send feedback. Ranked here because it is small and helps most once people use
the app.

- `contact@fiare.app` already receives mail (BRF-002).
- Questions for the Brief: whether the link opens the user's email app or a form inside the app (more to build and run),
  what happens on a device without an email app, and whether the message is filled in with the app version and platform,
  which the user should see before sending.

## 8. Translate the app into Romanian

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

## 9. Push notifications

Let the server send notifications to the user's devices, as a shared base for the features that need it (Tibi,
2026-12-24). Today the app has no notifications of any kind.

- Who may need it: workout reminders (item 10), if the phone can't set them itself, and rest timer alerts on the web
  (BRF-006 leaves them out). The rest timer on Android and iOS can do without it. The leaderboard results (item 12) do need a server, and
  the recap (item 11) may. Pick this item up together with the first feature that really needs a server, so that it isn't
  built for nothing.
- Involves: Firebase Cloud Messaging for Android and Apple's push service for iOS, a place on the server for each user's
  devices, asking for permission, a way to turn notifications off, and a check of the privacy notice.
- Questions for the Brief: whether the web app gets them too (on an iPhone only after the user adds it to the Home
  Screen), which service sends them and what it costs, and what happens to a device's registration when the user logs out
  or deletes the account.

## 10. Schedule workouts and get reminders

Plan a workout for a coming day, with its exercises and sets, and get a push notification that reminds you of it (Tibi,
2026-12-23).

- New to the product: today a workout can't be dated in the future (CP-001/BR-10, US-4.AC-9), so a scheduled workout is
  either a kind of its own or changes that rule. It must not count towards the PRs or the previous performance.
- Decided by Tibi: a scheduled workout holds its planned exercises and sets, not only a date and time, and the
  notifications are reminders of scheduled workouts.
- Questions for scheduling: whether a planned set needs both reps and weight, whether a workout can repeat weekly or be
  planned from an earlier one (close to routines, which BRF-001 Q-8 left out), how the calendar tells it apart from a
  logged one, how the planned sets become the logged ones when the user trains, and what happens to one that is missed.
- Questions for the reminders: whether the phone can set them itself or a server has to send them (item 9), whether
  the web app gets them too, how long before the workout they come, and how the user turns them off.
- Builds on the unfinished workout and the calendar of BRF-005.

## 11. Weekly and monthly recap

A "wrapped" at the end of each week and month: a few screens that sum up the user's own training and new records, with a
notification when it is ready (Tibi, 2026-12-24). Kept apart from the leaderboards (item 12) because it uses only the
user's own data, so it works from the first user on and shows nothing to anyone else.

- What it could show, all from data the app already has: the number of workouts, the total volume (weight × reps, added
  up) and the volume per muscle group, the heaviest set, the new PRs, and the change from the week or month before. Every
  exercise already has a main muscle group, so "chest volume" needs no new data from the user.
- The recap itself doesn't need push notifications (item 9): it can be a screen that opens from the app. A notification
  that only says the recap is ready could perhaps be set by the phone; one with results in it, such as "3 new PRs this
  week", more likely needs a server.
- If leaderboards are built, the user's ranks become one more screen of the recap, and one notification covers both.
- Close to extras that the visual refresh left for a later Brief: the month's workout count and "muscle groups this
  week" (BRF-003 Q-2).
- Questions for the Brief: whether the month gets one too (Tibi's idea was the end of the week), and what happens when
  both end together; when a week ends, in the user's own time zone; whether the recap changes when a workout is added or
  edited afterwards; what someone who didn't train sees, and whether they are notified at all; whether earlier recaps can
  be opened again; whether it can be shared as an image; and how the user turns the notification off.

## 12. Leaderboards

Weekly and monthly rankings against other users, with a push notification at the end of the period, such as "You ranked
8th in bench press weight and 3rd in chest volume" (Tibi, 2026-12-24). Ranked last because a ranking means little until
enough people use the app, and because it builds on push notifications (item 9) and the recap (item 11).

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
