# Roadmap

Features planned for later, highest priority first. Nothing here is approved work yet: each item becomes a Brief in
[`sdlc/`](sdlc/README.md) when it is picked up, and the Brief, not this list, then says what gets built. Reorder the list
to change the priorities; remove an item once its Brief is approved.

| # | Feature | Status |
|---|---|---|
| 1 | [Custom domain for the web app](#1-custom-domain-for-the-web-app) | Planned as BRF-002, not written yet |
| 2 | [Import workouts from a handwritten notebook with the camera](#2-import-workouts-from-a-handwritten-notebook-with-the-camera) | Idea |
| 3 | [Redesign the calendar and add-workout screens on web](#3-redesign-the-calendar-and-add-workout-screens-on-web) | Idea |

## 1. Custom domain for the web app

Serve the web app at the product's own domain instead of its CloudFront address (`*.cloudfront.net`), so there is an
address worth sharing and bookmarking.

- Already planned as BRF-002, the "own domain" Brief ([constitution Q-1](sdlc/constitution.md#q-1)).
- A domain also unlocks a named sender ("Liftbook") for the account emails through Amazon SES, which was deferred to
  BRF-002 ([ARCH-002/Q-1](sdlc/artifacts/visual-refresh/ARCH-002.md#q-1)).
- Involves: buying or choosing the domain, a certificate and DNS for CloudFront, the Cognito and API settings that name
  the web app's address, and the privacy notice at `/privacy`.

## 2. Import workouts from a handwritten notebook with the camera

Photograph pages of a paper training notebook and turn them into logged workouts, so past training history comes into
the app without typing it in.

- Questions for the Brief: which platforms take the photo (Android, iOS, web), how the handwriting is read (on-device
  text recognition or a cloud service, and what that costs), how the user checks and corrects what was read before it is
  saved, and how exercises written in the notebook are matched to the app's exercises.

## 3. Redesign the calendar and add-workout screens on web

Redesign the calendar and the screen for adding a workout in the web app, so they make use of a desktop-sized window
rather than the phone layout.

- Builds on the current calendar and workout logging, and on the visual refresh (BRF-003).
