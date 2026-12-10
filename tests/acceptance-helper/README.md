# Acceptance helper and local stand-in (COMP-11)

Two programs for the end-to-end level (TST-001 strategy):

- **The helper** (`server/`, `client/`): runs on the CI runner against dev and gives device and browser tests the codes and the
  Cognito admin calls (PLAN-001/TASK-12). See `Main.kt`.
- **The local stand-in** (`server/.../standin/`, PLAN-001/TASK-61): runs the browser e2e level on your machine, with no AWS
  account. It never replaces the post-deployment run against dev, which stays the proof `check_cases.py` gates.

## Run the browser e2e level locally

```sh
tests/acceptance-helper/run-browser-e2e-local.sh                       # every browser e2e test
tests/acceptance-helper/run-browser-e2e-local.sh --tests '*SignUpE2eTest*'   # arguments go to :acceptance:e2eBrowserTest
```

The script builds the web app from the current checkout (`:app:wasmJsBrowserDistribution`, with the stand-in's addresses as its
`fitness.*` build configuration), starts the stand-in, runs `:acceptance:e2eBrowserTest` against it and stops it. Results:
`tests/acceptance/build/test-results/e2eBrowserTest/`, screenshots in `tests/acceptance/build/e2e-artifacts/`. Failing tests do not
fail the build (see `tests/acceptance/build.gradle.kts`): read the JUnit results.

Needs JDK 21 and Playwright's Chromium (the script installs it with `:acceptance:installPlaywrightBrowsers`). Ports 47620 (web
app and API), 47621 (Cognito) and 47613 (helper) must be free; `STANDIN_WEB_PORT` and `STANDIN_COGNITO_PORT` change the first two.
Headless Chromium only: the release matrix's other browsers are not supported.

## What the stand-in is

One JVM process, bound to `127.0.0.1` only, holding everything in memory, with no real credentials and no AWS call:

| Part | What it does |
|---|---|
| Web app | serves the web app's local build (`app/build/dist/wasmJs/productionExecutable`) |
| API | runs COMP-6's own router (`apiRouter`, DES-001.openapi.yaml) in-process, against in-memory stores in place of the table and the user pool. An API-Gateway-like layer answers 401/403 for a missing or invalid token or a token without the scope (DES-001 §6) |
| Cognito | the JSON API actions the COMP-1 client makes: SignUp, ConfirmSignUp, ResendConfirmationCode, InitiateAuth (SRP and refresh), RespondToAuthChallenge, RevokeToken, ForgotPassword, ConfirmForgotPassword. SRP is checked on the server, so a wrong password fails. Codes are stored instead of emailed |
| Helper | the helper's protocol on port 47613, backed by the same state: `newestCode`, `accountStatus`, `deleteUser`, `logWorkout` |

The app calls `https://cognito-idp.<region>.amazonaws.com/` and has no setting for another address. The script therefore starts
Playwright's headless Chromium through a wrapper that adds two flags, `--host-resolver-rules` (that host goes to the stand-in) and
`--ignore-certificate-errors` (the stand-in's certificate is self-signed, made at start-up). Neither the tests nor the app change.

## What it does not cover

- Cognito's limits: no lockout and no rate limit, so the "too many attempts" cases need dev.
- Real expiry of codes and tokens, email delivery and the dev code catcher itself.
- The privacy-notice pre-sign-up trigger is mimicked only as "refuse a sign-up without the attribute".
- Account deletion runs at once, not asynchronously.

## Debugging a failing case

`STANDIN_LOG_REQUESTS=1 tests/acceptance-helper/run-browser-e2e-local.sh ...` makes the stand-in print one line per Cognito action
and API call (the action, or method and path, and the status or error name; never a body, an email, a code or a token). The script
prints these lines, counted, after the run.
