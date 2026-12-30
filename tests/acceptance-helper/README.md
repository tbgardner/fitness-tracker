# Acceptance helper and local stand-in (COMP-11)

Two programs for the end-to-end level (TST-001 strategy):

- **The helper** (`server/`, `client/`): runs on the CI runner against dev and gives device and browser tests the codes and the
  Cognito admin calls (PLAN-001/TASK-12). See `Main.kt`.
- **The local stand-in** (`server/.../standin/`, PLAN-001/TASK-61): runs the browser and Android e2e levels on your machine, with no
  AWS account. It never replaces the post-deployment run against dev, which stays the proof `check_cases.py` gates.

## Run what can run without dev: one command

```sh
tests/acceptance-helper/run-e2e-local.sh                      # the browser level, then the Android level
tests/acceptance-helper/run-e2e-local.sh --web /tmp/results   # one level (--web or --android); the JUnit results also go to the folder
```

Run it before a round of the acceptance tests against dev. It prints `FAILED <class> > <test>` for each failed test and the totals. Exit
code: 0 every test passed, 1 both levels ran and a test failed, 2 a level could not run (which says nothing about the app). It leaves nothing running, also
when it is stopped. The cases in `dev-only-cases.txt` need the real dev and are left out; add a case there only for that reason, never
because it fails. No local run can reach dev or prod.

## Run the Android e2e level locally

```sh
tests/acceptance-helper/run-android-e2e-local.sh
tests/acceptance-helper/run-android-e2e-local.sh -Pandroid.testInstrumentationRunnerArguments.class=<class>#<test>
```

It builds the debug app with the stand-in's addresses, starts the stand-in and an emulator of its own (`fiare-local-e2e-api34`, without a
window), and runs `.github/scripts/run-android-e2e.sh`, the script of the post-deployment job. It also builds the earlier app of
TST-007/TC-5.3.1 and TC-5.3.2 (`.github/scripts/earlier-app.sh`), once per commit and addresses, and puts it on the emulator. `LOCAL_E2E_KEEP_EMULATOR=1` leaves the
emulator on for the next run. Results: `tests/acceptance-android*/build/outputs/androidTest-results/connected/`, screens in
`build/e2e-screens/`.

Needs the Android SDK with its emulator and command-line tools, and once: `sdkmanager "system-images;android-34;google_apis;arm64-v8a"`
(`x86_64` on an Intel machine). It must be a "Google APIs" image: the run needs `adb root`, which "Google Play" images refuse.

The app is the normal debug build, so the emulator is set up for it, with mounts that a restart undoes: the Cognito host name leads to
the stand-in (`adb reverse`), and the stand-in's throwaway certificate is trusted. The script checks the first before a test starts.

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
app and API), 47621 (Cognito), 47622 (`www.fiare.app`) and 47613 (helper) must be free; `STANDIN_WEB_PORT`, `STANDIN_COGNITO_PORT` and
`STANDIN_WWW_PORT` change the first three.
Headless Chromium only: the release matrix's other browsers are not supported.

### The `www` address: `STANDIN_WWW_REDIRECTS` (FLC-151)

The script starts the stand-in with `STANDIN_WWW_REDIRECTS=own-origin`: a `www.` host then answers 301 to the stand-in's own web address
(`http://127.0.0.1:47620`) with the same path and query, instead of to `https://fiare.app`. The stand-in opens one more port for it, which
takes http and https (`standin/WwwPort.kt`), and the script leads the browser's `www.fiare.app` there. It also sets
`ACCEPTANCE_WWW_ADDRESSES=true`, which turns on the rows of a case that open `www.fiare.app` (TST-007 TC-4.1.2); dev has no such address, so
no pipeline sets it. `fiare.app` and every other `*.fiare.app` host still lead nowhere. Not set: no port, and the redirect as deployed.

### Holding answers back: `STANDIN_DELAY_MS`

```sh
STANDIN_DELAY_MS=200-300 tests/acceptance-helper/run-browser-e2e-local.sh
```

The stand-in answers at once, dev does not. With `STANDIN_DELAY_MS` it holds back every Cognito answer (before the call is carried
out, so the helper has a new code only when the app is about to get its answer) and every API answer. The value is a number of
milliseconds (`250`) or a range (`200-300`, a random time in it for each answer). Not set, empty or `0` is no delay. Any other
value stops the start with a message. The stand-in prints the delay in use at start.

What it catches: a control that moves, or a case that acts too early, when an answer arrives 100 ms or more after the screen
appeared (for example TC-4.1.1 and TST-002 TC-6.1.1 before FLC-041). What it doesn't: anything that comes from the web app's own
files (an image that loads late and moves a button: they are not held back), an OPTIONS preflight, the helper's protocol, and
iOS. The Android run takes it too.

When to use it: before merging a change to web screens or to the browser e2e tests, not for every change. A run took 4 min 2 s with 200-300 and 3 min 49 s without, both with the build.

## Provider sign-in: the stand-in provider's page and Cognito's sign-in address (PLAN-004/TASK-9)

For the e2e cases of TST-004 (social sign-in) the harness drives the stand-in provider's page (ARCH-004 D-8) by its texts:

- **Browser**: `support/ProviderPage.kt` in `src/e2eBrowser` (`ProviderPage(page).signIn(form, accessCode)`, `cancel()`, `fail()`, `awaitCallback(prefix)`), with
  `ProviderPageSmokeE2eTest` (no case id): it follows `https://<auth domain>/oauth2/authorize?...&identity_provider=TestGoogle` through the page to the
  callback address, without the app.
- **Android**: `ProviderSheet.kt` in `src/e2eAndroidBlackbox` (UiAutomator, the Custom Tab). It compiles with the module; its first run is the
  post-deployment job's.
- **Accounts and texts** (`client/.../ProviderAccounts.kt`, shared by every level): the page's words, and the accounts of TST-004 test_data: the fixed ones
  (ids and emails made as the integration level's `FixedProviderAccount` makes them, with no run slot: one set for every level and slot; the nine accounts are ten ids, `both@example.com` has a Google and an
  Apple id) and the six new-user ones (`newuser-<key>`, `user+newuser-<key>@example.com`).
- **Access code**: `AcceptanceHelper.testProviderAccessCode()`. Against dev the helper reads `fiare/dev/test-provider` (field `accessCode`; secret name in
  `TEST_PROVIDER_SECRET_NAME`) with the test role; the local stand-in makes its own at start. It is a secret: type it, never print it.
- **Resets** (FLC-077, FLC-078, FLC-080): `AcceptanceHelper.resetProviderNotice(provider, accountId)` puts a notice-step account back to "not accepted" (removes
  `custom:privacy_version` and the profile, never the user), and `resetProviderUserData(provider, accountId)` removes its workouts and custom
  exercises, never the user. The notice reset takes only `ProviderAccounts.noticeStep` (new.provider1 with Google, new.apple with Apple); the
  user-data reset takes `ProviderAccounts.userDataReset`: those two, returning-google with Google, returning-apple with Apple and hidden-apple
  with Apple. Both answer 0 when the account has no user yet.
- **Existence** (FLC-080): `AcceptanceHelper.providerUserExists(provider, accountId)` answers whether a new-user account has a user in the pool. It takes
  only `ProviderAccounts.newUsers` and only reads (AdminGetUser). A deletion on dev is asynchronous: poll it with a bounded timeout.
- **Build settings** of the dev builds (the deploy workflow and `dev-stack-properties.sh` pass them): `fitness.authDomain` (the sign-in address's host) and
  `fitness.testProviders=true`, which makes the two buttons use `TestApple` and `TestGoogle`. The tests get `acceptance.authDomain` (`DevStack.AUTH_DOMAIN`).
  The prod build gets neither.

The local stand-in (`standin/ProviderStandIn.kt`) serves, on its https port (the "auth domain" is `127.0.0.1:<port>`): Cognito's `/oauth2/authorize`,
`/oauth2/idpresponse` and `/oauth2/token` (authorization code with PKCE, public client), and the provider page itself: the real COMP-13 handler runs in the
process with an in-memory secret and usage count, so the page, its words and its cap of 45 billed users are dev's. Differences from dev:

- No pre-sign-up trigger: a provider user is never joined to a password account, and there is no federation event. The notice step is
  the API's, as in dev: a new provider user has no privacy-notice version until it accepts the notice. An unverified provider email comes back as `error=invalid_request`, as a refused sign-in does.
- The page's content security policy gets `http://127.0.0.1:*` as a form target, since the stand-in's web app is served over http.
- Cognito's own error pages do not exist: a bad authorize request answers 400 as plain text.

## Rest timer: notifications, the lock screen, rests of 15 seconds (PLAN-006/TASK-8)

Smoke tests of the harness (no case id; they use something of the test's own, never Fiare's rest alert):

- **Android** (`src/e2eAndroidBlackbox`): `PhoneControl` gives the two permissions through the shell (`pm grant` for notifications,
  `appops` for "Alarms & reminders"; a permission the app does not declare is no error, just not given), locks and unlocks the phone,
  opens another app, and turns airplane mode on and off. `BlackboxApp(permissions = ...)` gives them right after `pm clear`, before the
  app starts. `PhoneState` is a JUnit rule that puts the phone back after each test, also a failed one (airplane mode off, unlocked,
  and the lock screen off again where the image had it off). `Notifications` counts, finds and taps notifications; `OwnNotification`
  posts the test's own. "Closes Fiare" is `BlackboxApp.sendToBackgroundAndEndProcess` (never `am force-stop`, which cancels alarms).
  Airplane mode cuts the test's way to the helper: make the helper calls first. Run: `run-android-e2e-local.sh -Pandroid.testInstrumentationRunnerArguments.class=...PhoneHarnessSmokeBlackboxE2eTest`.
- **Browser** (`src/e2eBrowser`, `support/BrowserNotifications.kt`): `Visitor.recordNotifications()` records requests for the
  notification permission and notifications shown; `allowNotifications()`, `stayInOtherTab(ms)`. `Notification.permission` is read
  through the permissions API: headless Chromium keeps the former at `denied`. The app's address is `DevStack.WEB_APP_URL` only.
- **Rest settings** (`AcceptanceHelper.setRestTime`, `setRestTimer`, op `setRestSettings`): the helper signs in as the test user and
  calls `setRestTimer` / `setRestTime` with the user's token, in dev and in the local stand-in alike (the stand-in's gateway routes the
  three operations of ARCH-006 §6 to COMP-6's router). `setRestTime(email, password, "back-squat", 15)` makes a rest of 0:15. They work
  once the backend has the operations.

## What the stand-in is

One JVM process, bound to `127.0.0.1` only, holding everything in memory, with no real credentials and no AWS call:

| Part | What it does |
|---|---|
| Web app and pages | serves the web app's local build (`app/build/dist/wasmJs/productionExecutable`) and the pages of `web/` (`STANDIN_PAGES_DIR`) the way CloudFront does (`standin/Site.kt`, ARCH-007 §3.1). `STANDIN_LAYOUT` chooses the layout: `home-page` (default: the home page at `/` and `/about`, the app in `/app/`, `/app` answering 301 to `/app/` with its query, `www.fiare.app` as the `Host` answering 301 to `https://fiare.app/<path>`, anything else 404) or `root-app` (the earlier layout: the app at `/`) |
| Security headers | sends the headers of ARCH-007 D-8 with every file of the web port (`standin/SecurityHeaders.kt`): the content security policy, `nosniff`, `no-referrer` and HSTS. The hashes of the two inline scripts are computed from the pages in `STANDIN_PAGES_DIR` at start-up; without pages there are no headers. Keep it in step with `infra/lib/web-hosting/security-headers.ts` |
| API | runs COMP-6's own router (`apiRouter`, DES-001.openapi.yaml) in-process, against in-memory stores in place of the table and the user pool. An API-Gateway-like layer answers 401/403 for a missing or invalid token or a token without the scope (DES-001 §6) |
| Cognito | the JSON API actions the COMP-1 client makes: SignUp, ConfirmSignUp, ResendConfirmationCode, InitiateAuth (SRP and refresh), RespondToAuthChallenge, RevokeToken, ForgotPassword, ConfirmForgotPassword. SRP is checked on the server, so a wrong password fails. Codes are stored instead of emailed |
| Helper | the helper's protocol on port 47613, backed by the same state: `newestCode`, `accountStatus`, `deleteUser`, `logWorkout`, `resetProviderNotice`, `providerUserExists` and the others of `HelperProtocol` |

The app calls `https://cognito-idp.<region>.amazonaws.com/` and has no setting for another address. The script therefore starts
Playwright's headless Chromium through a wrapper that adds two flags, `--host-resolver-rules` (that host and `www.fiare.app` go to the
stand-in) and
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

## The e2e-prod level and its stand-in (PLAN-003/TASK-5)

`./gradlew :acceptance:installPlaywrightBrowsers :acceptance:e2eProdTest` runs the e2e-prod level (TST-003): read-only requests to the
prod addresses and a headless browser that opens the login screen and `/privacy`. It uses no account, no secret and sends no data
(ARCH-003 §11.2, CP-003/NFR-6). Sources: `tests/acceptance/src/e2eProd/`; results in `build/test-results/e2eProdTest/`, screenshots in
`build/evidence/<case-id>/`.

- **Driver** (`support/ProdDriver.kt`): `get`, `head` and `follow` over a socket. A redirect is not followed by `get`, so its status and
  `Location` are read. `certificate(host)` returns the certificate the host presented after the trust and the host name accepted it.
- **Browser** (`support/ProdBrowser.kt`): `prodBrowser(caseId) { page -> … }`; `acceptance.browser` picks the browser as for the browser e2e level.
- **Where the addresses lead**, by `-Pacceptance.prodTarget`:
  - `standin` (default): the tests start `standin/ProdStandIn.kt` in their own JVM. It listens on 127.0.0.1 only. It fakes `http://` and
    `https://www.` redirecting to `https://fiare.app`, serves a "Log in" page at `/` and the repository's privacy page at `/privacy`, with a
    certificate made at start-up that only the driver and the browser trust. Nothing leaves the machine. Chromium only (it gets the flags
    that lead `fiare.app` and `www.fiare.app` to the stand-in).
  - `live`: the real addresses. Only the deploy workflow's prod job sets it, after a prod deployment.
- The stand-in is not the proof: it shows the harness reaches the app. Its redirect status (301) is a guess of what prod will answer.
- The pull-request pipeline runs the smoke test (`ProdSmokeE2eProdTest`, no case id) against the stand-in.
