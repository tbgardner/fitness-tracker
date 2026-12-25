---
id: ARCH-004
type: architecture
title: "Fiare — sign in with Apple and Google"
version: 1
status: draft
parents:
  - id: CP-004
    version: 2
contracts:
  - ARCH-004.openapi.yaml
data_files: []
ui_components: [COMP-2, COMP-3, COMP-8]
owner: "Tiberiu (tech lead)"
drafted_by: "AI (architecture agent)"
created: 2026-12-25
updated: 2026-12-25
approved_by: null
approved_at: null
---

# Fiare — sign in with Apple and Google — Architecture

## 1. Summary
Apple and Google are added to the existing Cognito user pool as identity providers, and the apps start their sign-in the way Cognito documents: a browser sheet over the app (Custom Tabs on Android, `ASWebAuthenticationSession` on iOS, a redirect on the web) opens Cognito's authorize address with the provider named, and the app trades the returned code for the same Cognito tokens the password sign-in gives, so the API and its authorizer don't change. A pre-sign-up trigger (the existing Lambda, extended) joins a provider sign-in to an existing account only when both emails are verified, drops an unverified password sign-up, and refuses a password sign-up for an email that already has a provider account. A new provider account accepts the privacy notice on a step after the first sign-in: one new operation records it, and a gate in the API refuses every other operation until it is recorded. An inbound federation trigger on both pools keeps Apple's refresh token, in the environment's DynamoDB table, only so that deletion can end Apple's access with Apple's revoke call. Deletion is confirmed with the word DELETE for every account. In dev, a small stand-in provider (OpenID Connect, dev stack only) lets the automated tests run without real Apple or Google accounts. Added running cost about $1.30 per month, within the product's $10.

## 2. Inputs and constraints
- Change proposal: CP-004 v2 (parent Brief BRF-004 v1). Brief constraints carried forward: Cognito stays the identity service on the Lite plan and its pool is never replaced; infrastructure in CDK; no secrets in the repository; AWS cost ≤ $10 / month in total; tests add no cost (including Cognito's charge per active user); Apple and Google on Android 8.0+, iOS 16+ and the web; hands-off run.
- **A delta on ARCH-001, ARCH-002 and ARCH-003** (read through the feature folders `accounts` and `product`). Components keep their IDs; [COMP-13](#comp-13) is new. Where this Architecture differs from them on the same item, ARCH-004 wins once approved: the account-deletion confirmation (ARCH-001 §9 "Account deletion requires the email…"), the app clients of [COMP-4](#comp-4) (OAuth was off, [ARCH-001/D-11](../../archive/fitness-tracker/ARCH-001.md#d-11)), the pre-sign-up trigger ([ARCH-001/D-7](../../archive/fitness-tracker/ARCH-001.md#d-7)). [BRF-004/Q-2](BRF-004.md#q-2) decided that the provider's own page opens over the app on every platform.
- Constitution CON v3 applies; no exception is needed. CON/P-13: [COMP-4](#comp-4) changes get two review agents; the user pool is not replaced, and the pipeline refuses a change that would (`check-cdk-diff.py`).
- Usage assumptions: ARCH-001 §2 (100 users). Provider users are billed by Cognito like password users on Lite (10,000 free a month).
- **Not verified while drafting.** The AWS documentation could not be read in this run. Everything this Architecture assumes about Cognito that the Brief's §8 doesn't already cite is listed in §13 with the task that pins it first ([Q-8](#q-8)); the facts in the Brief's §8 are used as stated there.

## 3. Components
| ID | Component | Responsibility | Technology |
|---|---|---|---|
| <a id="comp-1"></a>COMP-1 | Shared module | The provider sign-in client ([D-1](#d-1), [D-7](#d-7)): build the authorize address with PKCE and state, trade the code for tokens, map the callback to success, *cancelled* or *failed*; the confirmation-word validator ([D-5](#d-5)); the API client's two new calls | Kotlin Multiplatform, Ktor |
| <a id="comp-2"></a>COMP-2 | Mobile app | The two buttons, the notice step, the new deletion dialog; the browser sheet (Custom Tabs, `ASWebAuthenticationSession`) and the `fiare` callback scheme ([D-7](#d-7)) | Compose Multiplatform |
| <a id="comp-3"></a>COMP-3 | Web app | The same screens; the redirect to Cognito and back to the web address ([D-7](#d-7)) | Compose Multiplatform for Web (Wasm) |
| <a id="comp-4"></a>COMP-4 | Identity | Apple and Google identity providers, the Cognito domain, OAuth on the two app clients, the pre-sign-up and inbound federation triggers' wiring and permissions ([D-2](#d-2), [D-3](#d-3), [D-6](#d-6)) | Cognito user pool (CDK) |
| <a id="comp-5"></a>COMP-5 | API gateway | One new route, `PUT /profile/privacy-notice` ([D-4](#d-4)) | API Gateway HTTP API |
| <a id="comp-6"></a>COMP-6 | API service (backend module) | The pre-sign-up trigger's join, drop and refusal logic, package `presignup` ([D-3](#d-3)); the notice gate and `acceptPrivacyNotice` ([D-4](#d-4)); the inbound federation trigger that stores Apple's refresh token, package `federation` ([D-6](#d-6)); the new deletion confirmation and the Apple step of deletion ([D-5](#d-5), [D-6](#d-6)) | Kotlin/JVM 21 on Lambda |
| <a id="comp-8"></a>COMP-8 | Web hosting | The privacy notice's new version and its text about Apple and Google ([D-10](#d-10)); the web app is served on its root address, which is the web callback ([D-7](#d-7)) | S3, CloudFront |
| <a id="comp-10"></a>COMP-10 | Observability & cost | One alarm: the stand-in's monthly cap reached ([D-8](#d-8)); none on a failed Apple step or a failed store, which the 202 body and US-6.AC-5 already show ([D-6](#d-6)) | CloudWatch |
| <a id="comp-11"></a>COMP-11 | Delivery | Address and provider settings in `infra/lib/config.ts`; the app build configuration; the secret check script ([D-9](#d-9)); `sdlc/scope.yaml` gets [COMP-13](#comp-13)'s paths from the first task that needs them | CDK, GitHub Actions |
| <a id="comp-13"></a>COMP-13 | Test identity provider (dev only) | An OpenID Connect stand-in for Apple and Google in the dev stack, so that automated tests don't need real accounts ([D-8](#d-8)). New paths: `infra/lib/identity/test-provider/**`, `infra/test/identity/test-provider/**` and the backend package `testprovider` (`backend/src/*/kotlin/io/github/tbgardner/fitness/backend/testprovider/**`) | Lambda function URL (Kotlin/JVM 21), CDK |

[COMP-7](../../archive/fitness-tracker/ARCH-001.md#comp-7) (database) and [COMP-9](../../archive/fitness-tracker/ARCH-001.md#comp-9) (email) are unchanged: no new table or item shape for users (§5), and provider accounts get no account email.

### 3.1 Public interfaces between components
**Provider sign-in in [COMP-1](#comp-1)** (next to the Cognito client of [ARCH-001/D-11](../../archive/fitness-tracker/ARCH-001.md#d-11), which keeps every password operation):

| Operation | Input | Success | Behaviour |
|---|---|---|---|
| beginProviderSignIn | provider (`apple` or `google`) | an address to open, plus the state to keep until the callback | Builds `https://<auth domain>/oauth2/authorize?response_type=code&client_id=…&redirect_uri=…&scope=openid email aws.cognito.signin.user.admin&identity_provider=<Cognito name of the provider>&state=…&code_challenge=…&code_challenge_method=S256`. The state and the PKCE verifier are random, kept in memory (mobile) or in session storage (web) until the callback |
| completeProviderSignIn | the callback address | signed in, or one of the results below | Checks `state`; when the callback has `code`, trades it at `https://<auth domain>/oauth2/token` (`grant_type=authorization_code`, PKCE verifier, no secret: the clients are public) and stores the tokens through the token storage, so the session becomes *signed in* as after `signIn`. Then the app calls getProfile ([D-4](#d-4)) |

Results are two new cases in the closed set of auth errors ([ARCH-001 §3.1 "Auth errors"](../../archive/fitness-tracker/ARCH-001.md#d-11)): **ProviderCancelled** (the user closed the sheet or the page, or the callback has `error=access_denied` or an `error_description` containing `user_cancelled_authorize`) and **ProviderFailed** (the sheet can't open, no network, `state` differs, the token call fails, or any other callback error, including the trigger's refusal, [D-3](#d-3)). `AccountExists` also comes from a refused password sign-up ([D-3](#d-3)). Message resource keys: `auth_error_provider_cancelled`, `auth_error_provider_failed`; `auth_error_account_exists` now also points to the Apple and Google buttons ([CP-004/US-4.AC-6](CP-004.md#us-4-ac-6)).

**Configuration** passed to the app builds (stack outputs, not secrets, as in [ARCH-003 §3.1](../custom-domain/ARCH-003.md)): `AuthDomain` (the Cognito domain host), the existing client ids, and the redirect addresses of [D-7](#d-7). A dev build also accepts `testProviders` (a build setting, absent from prod builds) that makes the two buttons use the stand-in's provider names ([D-8](#d-8)).

**Stack outputs added:** `AuthDomain` (both stacks); `TestProviderUrl` (dev only).

### 3.2 Screen texts
Only the rows this change adds or changes. Every other screen and word of ARCH-001 §3.2, ARCH-002 §3.2 and ARCH-003 §3.2 is unchanged. Wording of the buttons follows Apple's and Google's button rules ("Continue with …" is allowed by both). The UX design (UXD-004, drafted alongside) decides how they look; where its §3 uses other screen names, this table's names follow it at its approval.

| Screen | Control | Text |
|---|---|---|
| Log in | Provider button | "Continue with Apple" (the Apple logo as its icon; accessibility label the same) |
| Log in | Provider button | "Continue with Google" (the Google logo as its icon; accessibility label the same) |
| Log in | Divider between the buttons and the form | "or" |
| Sign up | Provider button | "Continue with Apple" |
| Sign up | Provider button | "Continue with Google" |
| Sign up | Divider between the buttons and the form | "or" |
| Log in, Sign up | Cancelled message (string resource `auth_error_provider_cancelled`) | A line saying the sign-in was cancelled, shown on the screen the user started from ([CP-004/US-4.AC-3](CP-004.md#us-4-ac-3)); the tests compare with the resource's value |
| Log in, Sign up | Failed message (`auth_error_provider_failed`) | A line saying the sign-in failed and to try again or to use email and password ([CP-004/US-4.AC-4](CP-004.md#us-4-ac-4)) |
| Sign up | Account-exists message (`auth_error_account_exists`) | The existing line, with "Log in" and "Forgot password" as today, and a sentence that the Apple and Google buttons can be used ([CP-004/US-4.AC-6](CP-004.md#us-4-ac-6)) |
| Signing in (after the provider page, while the code is traded) | Heading | "Signing you in" |
| Notice step | Heading | "One more step" |
| Notice step | Checkbox | "I accept the privacy notice" (Change proposal, [CP-001/US-1.AC-2](../../archive/fitness-tracker/CP-001.md#us-1-ac-2), unchanged) |
| Notice step | Link under the checkbox | "Read the notice" (unchanged) |
| Notice step | Button | "Continue" |
| Notice step | Link | "Already have an account? Log in with your email" (Change proposal) |
| Delete account dialog | Heading | "Delete your account" (unchanged) |
| Delete account dialog | Field label | "Type DELETE to confirm" (replaces "Confirm your email") |
| Delete account dialog | Button | "Confirm deletion" (unchanged) |
| Delete account dialog | Apple note (string resource `account_info_remove_apple_access`) | A line, shown after deletion when `appleAccessRemoved` is false, saying the user can remove Fiare in their Apple account settings ([CP-004/US-6.AC-5](CP-004.md#us-6-ac-5)) |
| Privacy notice (web page `/privacy`) | Version line | "Version <yyyy-MM-dd>", for example "Version 2027-01-12": the new date ([D-10](#d-10)) |
| Privacy notice (web page `/privacy`) | Heading | "Signing in with Apple or Google" |
| Privacy notice (web page `/privacy`) | Paragraph | "If you sign in with Apple or Google, they are used only to sign you in. Fiare takes only your email address and your Apple or Google user id from them. From Apple it also keeps a token, only to end Fiare's access to your Apple account when you delete your Fiare account." |
| Test provider page (dev only, [COMP-13](#comp-13)) | Heading | "Test sign-in with <Apple or Google>" |
| Test provider page | Fields | "Account id", "Email", "Access code" |
| Test provider page | Checkboxes | "Email is verified" (checked at first), "Hide my email" (Apple only) |
| Test provider page | Buttons | "Sign in", "Cancel", "Fail" (answers with a provider error, [CP-004/US-4.AC-4](CP-004.md#us-4-ac-4)) |

The browser sheet shows Apple's or Google's own page; its words are theirs and no test relies on them (real sign-ins are manual cases).

## 4. Decisions

### <a id="d-1"></a>D-1: Cognito's authorize endpoint in a browser sheet, one code flow for all three platforms
- **Decision:** Provider sign-in is Cognito's authorization-code flow with PKCE at the user pool's domain ([D-2](#d-2)), as [BRF-004/Q-2](BRF-004.md#q-2) decided. The apps use the existing mobile and web app clients with OAuth turned on (`authorizationCodeGrant` only; scopes `openid`, `email` and `aws.cognito.signin.user.admin`; the last one is what the API's authorizer requires, [ARCH-001 §6](../../archive/fitness-tracker/ARCH-001.md#d-11)). Tokens from this flow are Cognito's access, id and refresh tokens, stored and refreshed exactly as after the password sign-in ([ARCH-001/D-11](../../archive/fitness-tracker/ARCH-001.md#d-11)); the API, its authorizer and the Cognito client's `accessToken`, `signOut` and refresh are unchanged. The password sign-in (SRP) is untouched ([CP-004/BR-7](CP-004.md#br-7)). The clients list only the providers as supported identity providers, not Cognito's own, so the hosted login page offers no password form and sign-up of its own.
- **Alternatives:** The phone's own Apple and Google dialogs with Fiare's server code checking them (the Brief's option 2: smoother, but own token checking and a way to hand the result to Cognito, which has no documented one); AppAuth libraries per platform (two native libraries and none for the web, against one shared client); new app clients only for providers (a second client id per platform in the API authorizer's audience and in every app build, for no isolation gain).
- **Consequences:** One flow to build and test on three platforms. A new sheet step (Apple's or Google's page opens under a Cognito address, which iOS names in its consent alert). The two app clients are updated in place, not replaced; `check-cdk-diff.py` shows it for the tech lead's review. Logging out of Fiare doesn't log the user out of Google or Apple.

### <a id="d-2"></a>D-2: The two providers in the pool, with the least they can give
- **Decision:** [COMP-4](#comp-4) adds the identity providers `SignInWithApple` and `Google` to each pool and a Cognito domain with the prefix `fiare-dev-auth` (dev) and `fiare-prod-auth` (prod): `https://fiare-dev-auth.auth.eu-central-1.amazoncognito.com` and `https://fiare-prod-auth.auth.eu-central-1.amazoncognito.com` ([Q-7](#q-7)). Google: scopes `openid email` only; attribute mapping `email` and `email_verified`. Apple: scope `email` only (no `name`); attribute mapping `email`. Nothing else is mapped, so what Fiare stores is the email address, its verified flag and the provider's id, which is the part of the Cognito user name after the provider prefix (`Google_<id>`, `SignInWithApple_<id>`) and the pool's `identities` attribute ([CP-004/BR-4](CP-004.md#br-4)). The providers' keys are never in the repository: the CDK reads them at deploy time with Secrets Manager dynamic references from the secrets of [D-9](#d-9), shared by dev and prod. The same CDK change keeps `featurePlan: LITE` and everything else of the pool as it is (no Schema, sign-in alias or name change: any of those replaces the pool, BRF-004 §9).
- **Alternatives:** A custom domain such as `auth.fiare.app` (a certificate in us-east-1 and DNS, for a name the user sees only in a consent alert); a generic OpenID Connect provider for Apple and Google (billed apart with only 50 free users, [BRF-004 §8](BRF-004.md)); separate Google and Apple keys per environment (twice the secrets and consoles for no gain: both environments' return addresses are registered once).
- **Consequences:** The domain prefix is global in the region: if `fiare-prod-auth` is taken, the deploy fails and the name is changed in `config.ts` and in the two consoles (§13). Each environment's redirect address is `https://<domain>/oauth2/idpresponse`, registered in the human setup (§10.1).

### <a id="d-3"></a>D-3: One account per verified email, decided in the pre-sign-up trigger
- **Decision:** The existing pre-sign-up trigger ([ARCH-001/D-7](../../archive/fitness-tracker/ARCH-001.md#d-7), package `presignup`) now handles two cases and runs in both stacks.
  1. **Password sign-up** (`PreSignUp_SignUp`): as today it refuses a missing privacy version. New: it looks up accounts with the same email (ListUsers, filter `email = "<address>"`); when one belongs to a provider (a user name with a provider prefix), it refuses with the message `ACCOUNT_EXISTS`, which the Cognito client maps to *AccountExists* ([CP-004/US-4.AC-6](CP-004.md#us-4-ac-6), [CP-004/BR-2](CP-004.md#br-2), [CP-004/BR-3](CP-004.md#br-3)). Cognito itself refuses a second password account.
  2. **Provider sign-in** (`PreSignUp_ExternalProvider`): (a) If the email is not verified at the provider (Google's mapped `email_verified` is not `true`; Apple's emails are always verified) the trigger refuses ([CP-004/US-4.AC-5](CP-004.md#us-4-ac-5)); the app shows *ProviderFailed*. (b) It looks up accounts with that email. A match that is disabled (a deletion has started) refuses, so no second account appears while a deletion runs. (c) A password account that is `CONFIRMED` with a verified email is the destination, else a provider account with the email (verified, as its flag came from the provider) is. The trigger calls `AdminLinkProviderForUser` to link the new provider identity to it, so the sign-in is to that account, with its workouts and without a notice step ([CP-004/US-3.AC-1](CP-004.md#us-3-ac-1), [CP-004/US-3.AC-2](CP-004.md#us-3-ac-2), [CP-004/US-3.AC-3](CP-004.md#us-3-ac-3), [CP-004/US-3.AC-5](CP-004.md#us-3-ac-5), [CP-004/BR-1](CP-004.md#br-1)). (d) A password account that is `UNCONFIRMED` is deleted (`AdminDeleteUser`) and the sign-in goes on as a new account, so its password and 6-digit code let nobody in ([CP-004/US-3.AC-4](CP-004.md#us-3-ac-4)). (e) A match that is neither (an account whose email was changed and not verified again) is ignored: it is not a way into anything. (f) No match: Cognito creates the provider account, which has no privacy version yet ([D-4](#d-4)).
  The trigger's role may call `ListUsers`, `AdminLinkProviderForUser` and `AdminDeleteUser` on its stack's pool only; the policy is a separate CDK `Policy` attached to the role after the pool exists (the pool refers to the function, so the function's role can't refer to the pool). It logs the case it took (`joined`, `dropped-unverified`, `refused-unverified`, `refused-disabled`, `new`) and the trigger source, never an email or a provider id ([CP-004/NFR-2](CP-004.md#nfr-2)).
- **Alternatives:** Let Cognito's hosted flow create a second account and merge later (a window with two accounts, and merging after first use is not possible, [BRF-004 §8](BRF-004.md)); keep an own table of provider ids and emails (a second source of truth for accounts, a change to the data model, and own token logic); join on any provider email without the verified checks (the takeover the Brief's §9 names).
- **Consequences:** Linking happens before a provider identity's first sign-in, which is the only time Cognito allows it ([BRF-004 §8](BRF-004.md)). If Cognito answers the first linked sign-in with an error instead of tokens (a known behaviour that is not verified here, §13), the callback arrives with an error; [COMP-1](#comp-1) then starts the authorize request once more, silently, and only for that one error text, so the user sees no failure. The named test cases of [CP-004/NFR-3](CP-004.md#nfr-3) run against the real trigger and a real pool. Hidden Apple emails can't match anything, so [CP-004/US-7.AC-3](CP-004.md#us-7-ac-3) holds without code.

### <a id="d-4"></a>D-4: The notice step is a gate in the API, not only a screen
- **Decision:** A provider account is created by Cognito at its first sign-in with no `custom:privacy_version`. The apps call getProfile after every provider sign-in. For an account with no accepted version and no profile, getProfile and every other operation except acceptPrivacyNotice and requestAccountDeletion answer **403 `PRIVACY_NOTICE_REQUIRED`**; the app then shows the notice step. The step calls the new operation acceptPrivacyNotice (`PUT /profile/privacy-notice`, body: the version shown, `PRIVACY_NOTICE_VERSION`), which sets the attribute `custom:privacy_version` with `AdminUpdateUserAttributes` and creates the profile with `privacyAcceptedAt` = now; repeating it changes nothing. The gate is in the router, before any operation: it reads the caller's profile item; when there is none, it reads the account (AdminGetUser, as ensure-profile does) and answers 403 only when the account exists, is enabled and has no version. For every other case (profile found; account deleted or disabled; version present) behaviour is exactly as before, including the empty lists after a deletion ([ARCH-001 §9](../../archive/fitness-tracker/ARCH-001.md#d-7)). Joined accounts and password accounts have a version, so they never see 403. The API function gets `cognito-idp:AdminUpdateUserAttributes` on its stack's pool; the existing CDK test of Cognito admin permissions by resource is extended. The contract declares 403 once as a shared response (`PrivacyNoticeRequired`); contract tests accept it on every operation except the two exempt ones.
- **Alternatives:** Only a screen (a client that skips the step reads and writes freely, which [CP-004/US-5.AC-4](CP-004.md#us-5-ac-4) forbids); a Cognito pre-token-generation trigger that withholds tokens (token customisation is an Essentials feature, [FLC-045](../../archive/fitness-tracker/FLC-045.yaml)); a gate that always reads the account (an AdminGetUser on every request, against the throttling and cost of Cognito's admin API).
- **Consequences:** One profile read per data request (a DynamoDB GetItem, fractions of a cent). A user can still write `custom:privacy_version` on their own account through Cognito's own API, as they can set it at password sign-up today (the trigger checks only that a version is present): the record of acceptance is as strong as it is for password accounts, no stronger. The profile is created by acceptPrivacyNotice for provider accounts, so [CP-004/US-1.AC-3](CP-004.md#us-1-ac-3)'s "account created and usable" is that call.

### <a id="d-5"></a>D-5: Deletion is confirmed with the word DELETE
- **Decision:** requestAccountDeletion takes `{"confirmation": "<typed text>"}` instead of `confirmEmail`. A validator in [COMP-1](#comp-1) (used by the dialog and the backend, [ARCH-001/D-1](../../archive/fitness-tracker/ARCH-001.md#d-1)) accepts the text when it equals `DELETE` ignoring letter case, compared as typed: no trimming and no other word ([CP-004/BR-6](CP-004.md#br-6), [Q-3](#q-3)). Anything else answers 422 `CONFIRMATION_MISMATCH`; a body that is not JSON of that shape answers 422 `VALIDATION_ERROR`; the old `confirmEmail` body is refused the same way. The error code `EMAIL_MISMATCH` leaves the shared enum, `CONFIRMATION_MISMATCH` and `PRIVACY_NOTICE_REQUIRED` join it. The dialog's field is labelled "Type DELETE to confirm" and "Confirm deletion" stays disabled until the word is typed. The email is no longer read for deletion, so the Apple hidden address never matters ([CP-004/US-7.AC-2](CP-004.md#us-7-ac-2)).
- **Alternatives:** Keep both bodies for a while (a second way to confirm that [CP-004/BR-6](CP-004.md#br-6) forbids); a different word per language (not asked for).
- **Consequences:** A breaking change of the contract: builds from before it can't delete an account (no public release exists yet). Acceptance tests of [CP-001/US-3.AC-2](../../archive/fitness-tracker/CP-001.md#us-3-ac-2) are retired by the Test design's cases for [CP-004/US-6.AC-1](CP-004.md#us-6-ac-1) (Plan rule 15). The deletion function, its queue and alarms are unchanged for what they do today.

### <a id="d-6"></a>D-6: Ending Apple's access at deletion with the refresh token that the inbound federation trigger stores
- **Decision:** Checked on 2026-12-25 with a real Apple sign-in in a temporary Cognito pool (Lite plan, eu-central-1) ([Q-9](#q-9)): the inbound federation trigger (LambdaConfig `InboundFederation`, `V1_0`) receives `refresh_token` in `request.attributes.tokenResponse`; Apple's `/auth/revoke` answered 200 and the token was then refused with `invalid_grant`. So the design is:
  - **Store.** An inbound federation trigger ([COMP-6](#comp-6), package `federation`, wired by [COMP-4](#comp-4)) on both pools. For `providerType` `SignInWithApple` it stores the refresh token under Apple's user id (`idToken.sub`), replacing the older one, and returns an empty `userAttributesToMap` so that the attributes stay unchanged ([D-2](#d-2)). A failed store never blocks the sign-in. No token is logged ([D-9](#d-9)). For any other provider it does nothing.
  - **Where.** The environment's DynamoDB table with its default encryption (§5). The token can't be used without the Apple key (`fiare/identity/apple`). It is deleted with the account, and also when the pre-sign-up trigger refuses the sign-in ([D-3](#d-3)).
  - **Revoke.** requestAccountDeletion calls an `AppleAccessRevoker` (interface in [COMP-6](#comp-6)) before it does what it does today (disable the user, start the deletion function). The revoker finds Apple's id in the account's `identities` ([AP-6](#ap-6)), reads the stored token, signs a client secret with `fiare/identity/apple` and calls `https://appleid.apple.com/auth/revoke`. A 200 means *removed*. A missing token or any error means *not removed*: it never stops the deletion ([CP-004/US-6.AC-5](CP-004.md#us-6-ac-5)) and makes the 202 body say `appleAccessRemoved: false`. The stored token is deleted with the account in both cases.
  - **One Services ID.** Dev and prod share one Services ID (`app.fiare.signin`, §10.1), so deleting a dev account can also end the same person's Apple access in prod.
- **Alternatives:** As [Q-1](#q-1) listed: (1) a second pass through Apple's page at deletion; (2) ending only Fiare's side and telling every Apple user to remove Fiare in their Apple account settings. Option 1 adds a step to deletion that users did not ask for; option 2 drops the last clause of [CP-004/US-6.AC-3](CP-004.md#us-6-ac-3). A Services ID per environment would stop the cross-environment effect, at the price of a second Services ID and its setup.
- **Consequences:** Fiare now keeps one secret-like value per Apple user. [CP-004/US-1.AC-5](CP-004.md#us-1-ac-5), [CP-004/BR-4](CP-004.md#br-4) and [CP-004/NFR-4](CP-004.md#nfr-4) allow it (CP-004 v2) and the notice says so ([D-10](#d-10)). The interface lets the tests of [CP-004/US-6.AC-5](CP-004.md#us-6-ac-5) fake Apple's failure at integration level; no automated test calls Apple, and the stand-in ([D-8](#d-8)) gives no real token, so the store and the revoke are shown by a fake revoker and the manual check of §10.2.

### <a id="d-7"></a>D-7: Where the sheet returns to
- **Decision:** Android and iOS return to `fiare://auth/callback`; the web returns to its own root address (`https://fiare.app/`, `https://dev.fiare.app/`), where the app, when it starts with `code` and `state` in its address and a stored state, completes the sign-in and shows "Signing you in" meanwhile, then removes the parameters from the address. The mobile callback is registered in both mobile clients' callback lists and the web address in the web client's; no `localhost` address ([Q-4](#q-4)). Android opens the address in a Custom Tab (`androidx.browser`, a new dependency named in `gradle/libs.versions.toml` by the task that adds it, CON/P-3) and receives the callback through an intent filter on the `fiare` scheme; iOS uses `ASWebAuthenticationSession` with the callback scheme `fiare`, in a session that is not ephemeral (so Apple's and Google's own sign-in is remembered by the system); the web navigates the whole page. Closing the sheet is *ProviderCancelled* on the mobile apps; on the web the user comes back by the browser's back button, where the app shows no error and nobody is signed in (the page was left, [CP-004/US-4.AC-3](CP-004.md#us-4-ac-3) is met by a callback with `error=access_denied`, which both providers give on Cancel).
- **Alternatives:** Universal and app links (a domain-association file per platform and a second way for the page to claim the address, for a flow that PKCE already protects); the `execute-api` or other addresses (not stable).
- **Consequences:** Another app can register the `fiare` scheme; it still can't use the code without the PKCE verifier. `app/src/androidMain` and `iosApp` changes (manifest, `Info.plist`) belong to [COMP-2](#comp-2). The store id check of [ARCH-002/D-10](../../archive/visual-refresh/ARCH-002.md#d-10) is unaffected.

### <a id="d-8"></a>D-8: A stand-in provider for automated tests, in the dev stack only
- **Decision:** [COMP-13](#comp-13) is a Lambda function with a function URL, in `fitness-dev` only (a CDK assertion test checks the prod stack has none of it, as for the code catcher). It serves an OpenID Connect provider: discovery, JWKS, an authorize page (the "Test provider page" of §3.2: the tester types an account id, an email, whether the email is verified, and for Apple whether to hide it, or presses Cancel or Fail), a token endpoint and a user-info endpoint. The dev pool gets two more identity providers of type OpenID Connect, `TestApple` and `TestGoogle`, which point at it; `TestApple`'s page offers "Hide my email" and then returns a `…@privaterelay.example.com` address. The user names Cognito makes for them have the prefixes `TestApple_` and `TestGoogle_`, and the trigger treats them exactly like the real prefixes (one table of prefixes in [COMP-6](#comp-6), the test ones only when the stack has the stand-in). The page asks for an **access code**, which only the stand-in and the test role can read (`fiare/dev/test-provider`, a secret generated by CDK; the stand-in's signing key is created on its first use and stored in the same secret). The real `Google` and `SignInWithApple` providers stay in the dev pool for the manual checks; a dev build with `testProviders` on uses the stand-in's names, one without it uses the real ones. Tests drive the page like a user does (web and Android by its texts; the iOS sheet by the manual cases). Cost guard (§11.2): the stand-in counts the distinct account ids it issued in the calendar month (one item per id in the dev data table, `TESTPROVIDER#<yyyy-MM>`) and refuses a new id after the 45th with an error page, so a run fails loudly instead of billing; the alarm of [COMP-10](#comp-10) tells the tech lead.
- **Alternatives:** Real Apple and Google test accounts driven by tests (their pages block automation and their terms forbid it); only unit and integration tests against synthetic events, with no sign-in through Cognito (the join, the notice step and the buttons would never meet a real pool); making the stand-in the dev pool's only provider (the manual checks on dev with real accounts, which the Brief asks for at the end, would not work).
- **Consequences:** Tests prove everything of Fiare, and the flow through Cognito, but not Apple's or Google's own pages: those are manual cases. OpenID Connect users are billed apart, with only 50 free a month, hence the cap and its place in §11.2. The dev stack gets a public web page that signs anyone in as any test account: dev holds only test data ([ARCH-001 §5.2](../../archive/fitness-tracker/ARCH-001.md#d-12)), the access code keeps strangers from using it, and the cap bounds the cost if they do.

### <a id="d-9"></a>D-9: Secrets, names and the checks that keep them out of the repository
- **Decision:** Two secrets are made by hand in AWS Secrets Manager (eu-central-1), named exactly: `fiare/identity/google` (JSON `clientId`, `clientSecret`) and `fiare/identity/apple` (JSON `servicesId`, `teamId`, `keyId`, `privateKey`). The CDK refers to them by name only. A new pipeline check (`.github/scripts/check-secrets.sh`, in the pull-request pipeline, with a fixture test, [ARCH-002/D-10](../../archive/visual-refresh/ARCH-002.md#d-10)'s style) fails when a tracked file contains a PEM private-key header, a Google client secret (`GOCSPX-…`), an Apple key id next to a private key, or a JWT. Logs follow [CON/P-6](../../constitution.md): the trigger and the functions of this change log no token, code, secret or email.
- **Alternatives:** GitHub environment secrets passed to the deploy (secrets in CI variables and in the synthesized template); SSM SecureString (CloudFormation can't resolve it into a Cognito provider); the keys in the pool by hand (not reproducible, and a CDK deploy would remove them).
- **Consequences:** $0.80 a month for the two secrets ($0.40 each). The deploy role's CloudFormation execution role must be allowed to read both; the bootstrap's default role already is. A key that leaks is replaced in the secret and redeployed (the renewal note is in the runbook).

### <a id="d-10"></a>D-10: The privacy notice names Apple and Google
- **Decision:** One task changes `web/privacy/privacy.html`: the version date (meta tag, "Version" line and `PRIVACY_NOTICE_VERSION` in the app) becomes the day the task writes it, and a section "Signing in with Apple or Google" is added with the paragraph of §3.2 ([CP-004/US-5.AC-6](CP-004.md#us-5-ac-6)). Nothing else in the notice changes. Existing accounts keep the version they accepted; no code compares versions ([CP-004/Q-3](CP-004.md#q-3), [ARCH-003/D-8](../custom-domain/ARCH-003.md#d-8)).
- **Also:** the same section says that Fiare keeps Apple's refresh token only to end its access to the user's Apple account at deletion ([CP-004/US-5.AC-6](CP-004.md#us-5-ac-6), [D-6](#d-6)).
- **Alternatives:** A separate page for providers (a second address to keep in step with the version).
- **Consequences:** The notice step's link and the sign-up form's link open the same page.

## 5. Data model

### 5.1 Entities
| Entity | Fields | Notes |
|---|---|---|
| Account (Cognito user) | `sub`, user name, `email`, `email_verified`, `custom:privacy_version`, enabled, identities | Unchanged shape. A provider account is a Cognito user named `Google_<id>` or `SignInWithApple_<id>`; a joined account is a password account with a linked identity. Nothing else from the provider is mapped or stored ([CP-004/BR-4](CP-004.md#br-4)) |
| Provider | `apple`, `google` (and `testapple`, `testgoogle` in dev) | Configuration in the pool ([D-2](#d-2)), not data |
| Provider account | an Account with an identity of a provider and no password | [CP-004/BR-3](CP-004.md#br-3): it has no password and the apps offer no way to add one |
| Password account | an Account made by sign-up, with a password | Unchanged |
| Verified email | `email_verified = true` on the account, or the provider's verified flag | Used by the join rule ([D-3](#d-3)) |
| Join | a linked identity on an existing Account | Made by the trigger; deleted with the account |
| Notice step / privacy acceptance | `custom:privacy_version` on the Account; `privacyNoticeVersion` and `privacyAcceptedAt` on the profile item | The profile item of ARCH-001 §5.1 is unchanged in shape; for a provider account it is created by acceptPrivacyNotice |
| Apple's refresh token | table item `pk APPLETOKEN#<Apple user id>`, `sk TOKEN`, attribute `refreshToken`, in `fitness-<env>` with its default encryption | Written by the inbound federation trigger, one per Apple user, replaced at each Apple sign-in; read and deleted by deletion; deleted with the account and when the pre-sign-up trigger refuses the sign-in ([D-6](#d-6)). Used only to end Apple's access ([CP-004/BR-4](CP-004.md#br-4)) |
| Hidden email | an Account whose `email` ends in the provider's relay domain | Stored like any email |
| Confirmation word | not stored | Compared in [COMP-1](#comp-1) and [COMP-6](#comp-6) ([D-5](#d-5)) |
| Test subject count (dev only) | table `fitness-dev`: `pk TESTPROVIDER#<yyyy-MM>`, `sk SUBJECT#<account id>` | The cap of [D-8](#d-8); no personal data |

### 5.2 Storage design
No new table or index. Two additions in the existing table: the dev-only counter item above, and one Apple refresh token item per Apple user ([D-6](#d-6)), which is deleted with the account. Everything stays in eu-central-1 ([CP-004/NFR-4](CP-004.md#nfr-4)); the Secrets Manager secrets and the stand-in are in eu-central-1 too.

### 5.3 Access patterns
| ID | Need | Implementation | Used by |
|---|---|---|---|
| <a id="ap-1"></a>AP-1 | The notice gate: is this caller allowed to use data operations? | GetItem of the caller's profile item; if none, AdminGetUser for `custom:privacy_version` | getProfile, every other data operation ([D-4](#d-4)) |
| <a id="ap-2"></a>AP-2 | Record the acceptance | AdminUpdateUserAttributes (`custom:privacy_version`), then a conditional put of the profile item (as ensure-profile does), then the profile is read back | acceptPrivacyNotice |
| <a id="ap-3"></a>AP-3 | Accounts with an email, for the join, the drop and the refusal | Cognito ListUsers with the filter `email = "<address>"`, at most 10 results | the pre-sign-up trigger |
| <a id="ap-4"></a>AP-4 | Join a provider sign-in to an account | Cognito AdminLinkProviderForUser | the pre-sign-up trigger |
| <a id="ap-5"></a>AP-5 | Drop an unverified password sign-up | Cognito AdminDeleteUser | the pre-sign-up trigger |
| <a id="ap-6"></a>AP-6 | The Apple identity of the deleting account | Cognito AdminGetUser, `identities` attribute | requestAccountDeletion |
| <a id="ap-7"></a>AP-7 | The stand-in's monthly count of distinct account ids | DynamoDB conditional put of `SUBJECT#<id>` under `TESTPROVIDER#<yyyy-MM>`, Query to count (≤ 45 items) | the test provider ([D-8](#d-8)) |
| <a id="ap-8"></a>AP-8 | Keep, read and delete Apple's refresh token | PutItem (replaces) of `APPLETOKEN#<Apple user id>` / `TOKEN`; GetItem; DeleteItem | the inbound federation trigger (put), the revoker (get), requestAccountDeletion and the pre-sign-up trigger's refusal (delete) ([D-6](#d-6)) |

## 6. API contract
Full contract in `ARCH-004.openapi.yaml`, a delta on the product's contract (operations not listed keep their definitions; [D-4](#d-4) adds the one 403 to them). Cognito's own sign-in endpoints are not part of this API.

| Operation | Method and path | Main stories |
|---|---|---|
| getProfile | `GET /profile` | [CP-004/US-2](CP-004.md#us-2), [CP-004/US-5](CP-004.md#us-5) |
| acceptPrivacyNotice | `PUT /profile/privacy-notice` | [CP-004/US-1](CP-004.md#us-1), [CP-004/US-5](CP-004.md#us-5), [CP-004/US-7](CP-004.md#us-7) |
| requestAccountDeletion | `POST /profile/deletion` | [CP-004/US-6](CP-004.md#us-6), [CP-004/US-7](CP-004.md#us-7) |

## 7. Business rule enforcement
| Rule | Implemented in | Enforced at |
|---|---|---|
| [CP-004/BR-1](CP-004.md#br-1) | [COMP-6](#comp-6) | The pre-sign-up trigger: join only when the existing account is confirmed with a verified email and the provider's email is verified; an unconfirmed password sign-up is deleted ([D-3](#d-3)). Integration tests against a real pool |
| [CP-004/BR-2](CP-004.md#br-2) | [COMP-6](#comp-6), [COMP-4](#comp-4) | The same trigger (provider sign-in joins; password sign-up is refused when a provider account has the email); Cognito's own username rule for two password accounts |
| [CP-004/BR-3](CP-004.md#br-3) | [COMP-4](#comp-4), [COMP-6](#comp-6) | A provider user has no password in Cognito; the trigger refuses a password sign-up for its email; the apps offer no way to add one; a reset for its email sends nothing ([CP-004/US-4.AC-7](CP-004.md#us-4-ac-7), §13) |
| [CP-004/BR-4](CP-004.md#br-4) | [COMP-4](#comp-4), [COMP-6](#comp-6) | Scopes and attribute mapping of [D-2](#d-2), and an empty `userAttributesToMap` from the federation trigger; Apple's refresh token is the one other value kept, deleted with the account ([D-6](#d-6)); a test lists every attribute of a provider account and checks that no token item is left after a deletion |
| [CP-004/BR-5](CP-004.md#br-5) | [COMP-6](#comp-6), [COMP-5](#comp-5) | The gate and acceptPrivacyNotice ([D-4](#d-4)), server side; the checkbox in [COMP-2](#comp-2) and [COMP-3](#comp-3) is the quick feedback ([ARCH-001/D-1](../../archive/fitness-tracker/ARCH-001.md#d-1)) |
| [CP-004/BR-6](CP-004.md#br-6) | [COMP-1](#comp-1), [COMP-6](#comp-6) | The validator of [D-5](#d-5) in the dialog and in requestAccountDeletion |
| [CP-004/BR-7](CP-004.md#br-7) | [COMP-4](#comp-4), [COMP-2](#comp-2), [COMP-3](#comp-3) | The password sign-in and sign-up are unchanged; nothing in the app or the pool requires a provider ([D-1](#d-1)) |

## 8. Non-functional requirements
| Requirement | How it is met | Verification |
|---|---|---|
| [CP-004/NFR-1](CP-004.md#nfr-1) | Providers are billed like password users on Lite; the stand-in's free allowance is guarded by a cap ([D-8](#d-8), §11) | The estimate in §11; Cost Explorer review after the first dev run; the tests' accounts reviewed against the cap |
| [CP-004/NFR-2](CP-004.md#nfr-2) | Secrets are read by name from Secrets Manager ([D-9](#d-9)); the triggers, the gate and the deletion code log no token (Apple's refresh token included), code, secret or email | The new secret-check script in the pipeline (this also covers [CP-001/NFR-8](../../archive/fitness-tracker/CP-001.md#nfr-8), which `check_architecture.py` reads as `CP-004/NFR-8` because [CP-004/NFR-2](CP-004.md#nfr-2) cites it); log assertions in the tests; two review agents |
| [CP-004/NFR-3](CP-004.md#nfr-3) | The conditions of [D-3](#d-3) (confirmed and verified on both sides; unconfirmed dropped; unverified provider email refused) | Named integration cases for [CP-004/US-3.AC-4](CP-004.md#us-3-ac-4) and its reverse, and two review agents |
| [CP-004/NFR-4](CP-004.md#nfr-4) | Pool, domain, secrets, stand-in and the token item in eu-central-1; mapping of [D-2](#d-2); Apple's refresh token only to end Apple's access, deleted with the account ([D-6](#d-6)) | CDK assertion tests on the region of every new resource; the attribute-list test of [CP-004/US-1.AC-5](CP-004.md#us-1-ac-5); a check of the stored token after a deletion and after a refused sign-in |
| [CP-004/NFR-5](CP-004.md#nfr-5) | The buttons are 48 dp or taller, labelled, and follow the providers' button rules; the notice step reuses the existing checkbox (§3.2) | The automated accessibility scan on every UI run; manual design review against the providers' rules before release |
| [CP-004/NFR-6](CP-004.md#nfr-6) | One redirect and one token call after the provider's page ([D-1](#d-1)); the notice step is one screen; no cold start on the path of the first screens beyond the existing API function's | Timed manual test at acceptance, once per provider (real accounts) |
| [CP-004/NFR-7](CP-004.md#nfr-7) | One flow on every client ([D-1](#d-1), [D-7](#d-7)) | Device and browser matrix with the stand-in on web and Android; real accounts by hand on iOS (§10.2) |

## 9. Security
- **Tokens and codes.** The authorization code is bound to a PKCE verifier and a random `state` that the app keeps until the callback; a callback with another `state` is *ProviderFailed* and nothing is stored. The app clients are public and have no secret. Tokens are stored as today ([ARCH-001/D-11](../../archive/fitness-tracker/ARCH-001.md#d-11)).
- **Hosted page side door.** The app clients list only providers as supported identity providers, so Cognito's hosted page never shows a password form or its own sign-up, and `custom:privacy_version` is not needed to be set there.
- **Account takeover** (the Brief's top risk): see [D-3](#d-3) and [CP-004/NFR-3](CP-004.md#nfr-3). The join needs both verified flags; an unconfirmed sign-up is deleted; an email changed on an account and not verified again is not a destination.
- **IAM.** The trigger's role: `ListUsers`, `AdminLinkProviderForUser`, `AdminDeleteUser` on its stack's pool. The API function: adds `AdminUpdateUserAttributes`. The inbound federation trigger's role: PutItem on the table, limited to the leading key `APPLETOKEN#*`. The pre-sign-up trigger's role adds DeleteItem on the same keys. The deletion path (API function and deletion function): GetItem and DeleteItem on the same keys, and read of the secret `fiare/identity/apple` for the revoker. The stand-in's role: PutItem and Query on `fitness-dev` limited to the leading key `TESTPROVIDER#*`, and read and write of its own secret. The CDK test of Cognito admin actions by resource ([ARCH-001 §9](../../archive/fitness-tracker/ARCH-001.md#d-7)) lists each new grant by role and pool.
- **Dev stand-in.** Only in `fitness-dev`; it needs the access code; it is capped ([D-8](#d-8)). A CDK test fails if prod has a test provider, the stand-in function, its secret or an OpenID Connect provider.
- **Secrets.** [D-9](#d-9). The repository is public: the new check blocks a committed key.
- **Apple's refresh token.** Kept only in the item of [D-6](#d-6), encrypted at rest by DynamoDB's default encryption, and useless without the Apple key in Secrets Manager. Never logged, never returned by an operation, never put in a Cognito attribute. A leaked Apple key is replaced as in §10.1.
- **Hidden emails.** The relay address is an ordinary email to Fiare; no email is sent to it today.
- **Review.** Changes to [COMP-4](#comp-4) and the trigger get two review agents, and the PM and tech lead read them in the digest before the production deployment (CON/P-13). A change that deletes or replaces the user pool, a table, a key or a secret needs the tech lead's entry in `sdlc/approved-infra-changes.txt`.

## 10. Environments and delivery
| Environment | Purpose | Deploys |
|---|---|---|
| dev (`fitness-dev`) | Automated tests and the manual checks with real accounts | Pool, domain `fiare-dev-auth`, real and test providers, the stand-in, secrets read at deploy; apps built with `testProviders` for tests |
| prod (`fitness-prod`) | Users | Pool, domain `fiare-prod-auth`, the real providers only; no stand-in, no test provider |

Deployment follows [ARCH-001/D-12](../../archive/fitness-tracker/ARCH-001.md#d-12): merges deploy dev; prod needs the tech lead's approval of the run.

### 10.1 Setup by a human before the first agent task
Everything below exists before any code does; the names are fixed here and used by the CDK, the apps and the tests. The runbook of the Plan's setup task lists these steps and read-only commands that fail while an output is missing.

| Step | Where | Exact name or value | Output the code reads |
|---|---|---|---|
| 1 | Apple Developer (Certificates, Identifiers & Profiles) | A **Services ID** with identifier `app.fiare.signin` and description "Fiare sign in" (dev and prod share it, [D-6](#d-6)); the description of the App ID `io.github.tbgardner.fitness` is `Fiare`: users see it as the app's name when they sign in with Apple (checked on 2026-12-25), and the icon comes from the published App Store app; with "Sign in with Apple" on, primary App ID `io.github.tbgardner.fitness`, domain `fiare-dev-auth.auth.eu-central-1.amazoncognito.com` and `fiare-prod-auth.auth.eu-central-1.amazoncognito.com`, return URLs `https://fiare-dev-auth.auth.eu-central-1.amazoncognito.com/oauth2/idpresponse` and `https://fiare-prod-auth.auth.eu-central-1.amazoncognito.com/oauth2/idpresponse` | Services ID `app.fiare.signin` |
| 2 | Apple Developer (Keys) | A key named `Fiare Cognito` with "Sign in with Apple" on and the App ID above; its `.p8` file, Key ID and the Team ID | secret `fiare/identity/apple` (step 5) |
| 3 | Apple Developer (Services, Sign in with Apple for Email Communication) | `fiare.app` registered, with `no-reply@fiare.app` as an email source, status verified (the records `fiare.app` already has from ARCH-003 [D-7](#d-7) are what Apple checks; if it asks for more, add them in Route 53) | none; nothing in code depends on it |
| 4 | Google Cloud | A project named `Fiare`; an OAuth consent screen: external, app name `Fiare`, user support and developer contact `contact@fiare.app`, home page `https://fiare.app`, privacy policy `https://fiare.app/privacy`, authorised domain `fiare.app`, scopes `openid` and `email`, **published to production**; an OAuth client of type Web application named `fiare-cognito` with authorised redirect URIs `https://fiare-dev-auth.auth.eu-central-1.amazoncognito.com/oauth2/idpresponse` and `https://fiare-prod-auth.auth.eu-central-1.amazoncognito.com/oauth2/idpresponse` | secret `fiare/identity/google` (step 5) |
| 5 | AWS Secrets Manager, eu-central-1, the product's account | `fiare/identity/google` = `{"clientId":"…","clientSecret":"…"}` and `fiare/identity/apple` = `{"servicesId":"app.fiare.signin","teamId":"…","keyId":"…","privateKey":"<the .p8 text>"}` | the two secret names of [D-9](#d-9) |
| 6 | AWS | The prefixes `fiare-dev-auth` and `fiare-prod-auth` are free in eu-central-1 (`aws cognito-idp describe-user-pool-domain --domain fiare-prod-auth` answers an empty description) | the two domain names of [D-2](#d-2) |
| 7 | GitHub (repository) | Nothing new: no new secret or variable. The deploy workflows read the stack outputs `AuthDomain` and `TestProviderUrl` as they read `ApiUrl` | none |

The renewal note: the Apple key and the Google client don't expire; a leaked key is revoked in its console, the secret is replaced and the stacks are redeployed.

### 10.2 Checks that need a person, prod or real accounts
Not automated, all after the last agent task, with the demo on dev first (hands-off: `when: final`):
- Real Apple and Google sign-in on Android, iOS and the web (dev), including a new account, a returning one, cancel and failure ([CP-004/US-1.AC-1](CP-004.md#us-1-ac-1), [CP-004/US-1.AC-2](CP-004.md#us-1-ac-2), [CP-004/US-2.AC-1](CP-004.md#us-2-ac-1), [CP-004/US-2.AC-2](CP-004.md#us-2-ac-2), [CP-004/US-4.AC-3](CP-004.md#us-4-ac-3)); hiding the email with Apple ([CP-004/US-7.AC-1](CP-004.md#us-7-ac-1)); a join with a real Google and Apple account ([CP-004/US-3](CP-004.md#us-3)).
- The timed run of [CP-004/NFR-6](CP-004.md#nfr-6) and [BRF-004/M-2](BRF-004.md#m-2), once per provider.
- Deleting an Apple account, then looking in the Apple account's settings for Fiare ([CP-004/US-6.AC-3](CP-004.md#us-6-ac-3), [D-6](#d-6)), including that the token item is gone; Google deletion and sign-in again ([CP-004/US-6.AC-4](CP-004.md#us-6-ac-4)).
- The buttons against Apple's and Google's design rules, a screen-reader pass on the notice step, and the count of accounts with an accepted version in the prod pool ([BRF-004/M-6](BRF-004.md#m-6)), after the prod deployment the PM starts with `sdlc/run.yaml → prod_deploy`.

## 11. Cost estimate
### 11.1 Running cost
Prices as known when drafting, not read from AWS today ([Q-8](#q-8)); without VAT, as [ARCH-003 §11](../custom-domain/ARCH-003.md) does.

| Service | Assumption | Estimate / month |
|---|---|---|
| Cognito, Lite plan, Apple and Google users | At most 100 users, far below the 10,000 free | $0 |
| Secrets Manager | `fiare/identity/google`, `fiare/identity/apple`, and `fiare/dev/test-provider` (dev), $0.40 each | $1.20 |
| Lambda (trigger, API function, stand-in), function URL | A few thousand invocations, within the free allowance | ≈ $0 |
| DynamoDB (gate reads, counter), CloudWatch logs and one alarm | Gate: one GetItem per request; one alarm | ≈ $0.12 |
| **Added** | | **≈ $1.30** |
| **Product total** | ARCH-003 §11 ≈ $5.40–6.35 plus this | **≈ $6.70–7.65**, within $10 ([CP-001/NFR-4](../../archive/fitness-tracker/CP-001.md#nfr-4)); the CP-004 cost NFR adds nothing else |

### 11.2 Paid services in development and tests
| Service | Used by | Billed unit, free allowance | Estimate per run / month | Guard |
|---|---|---|---|---|
| Cognito (dev), OpenID Connect users of the stand-in | Integration, UI and end-to-end runs that sign in through `TestApple` or `TestGoogle` (not the unit and contract levels) | Monthly active user of a general OpenID Connect provider: 50 free, then about $0.015 each | At most 14 distinct account ids per full run; 45 allowed per month, so about 3 full runs a month at $0, each part-run less | The stand-in refuses the 46th distinct id of a calendar month and the alarm of [COMP-10](#comp-10) fires ([D-8](#d-8)); the access code; a strategy that reuses the 14 fixed ids across runs; the tests never use real accounts |
| Cognito (dev), password and real-provider users | The existing runs, as before | Monthly active user, 10,000 free | $0 | Fixed accounts and the sign-up cap of FLC-046, FLC-047 |
| Secrets Manager | Deploys of dev and prod | $0.40 per secret per month | $1.20 per month (in §11.1) | Three named secrets; none created by a run |
| Apple, Google | Nothing automated: real accounts only in the manual checks | Free (the Apple developer membership is paid already) | $0 | By hand, never from a test or a pipeline job |
| Cognito (prod) | Manual acceptance | Monthly active user, 10,000 free | $0 (≤ 10 users) | By hand, never automated |

## 12. Acceptance criteria covered outside the API
| Acceptance criteria | Covered by |
|---|---|
| [CP-004/US-1.AC-1](CP-004.md#us-1-ac-1), [CP-004/US-1.AC-2](CP-004.md#us-1-ac-2) | [COMP-2](#comp-2), [COMP-3](#comp-3), [COMP-1](#comp-1): the buttons and the flow of [D-1](#d-1), [D-7](#d-7); [COMP-4](#comp-4): providers and domain ([D-2](#d-2)); [COMP-13](#comp-13) for the automated runs |
| [CP-004/US-1.AC-4](CP-004.md#us-1-ac-4), [CP-004/US-1.AC-5](CP-004.md#us-1-ac-5) | [COMP-4](#comp-4): no password for a provider user, attribute mapping ([D-2](#d-2)); [COMP-6](#comp-6): Apple's refresh token, the one other value kept ([D-6](#d-6)) |
| [CP-004/US-2.AC-1](CP-004.md#us-2-ac-1), [CP-004/US-2.AC-2](CP-004.md#us-2-ac-2), [CP-004/US-2.AC-4](CP-004.md#us-2-ac-4) | [COMP-1](#comp-1), [COMP-2](#comp-2), [COMP-3](#comp-3): the same flow and the unchanged sign-out and authorizer ([D-1](#d-1)) |
| [CP-004/US-3.AC-1](CP-004.md#us-3-ac-1), [CP-004/US-3.AC-2](CP-004.md#us-3-ac-2), [CP-004/US-3.AC-3](CP-004.md#us-3-ac-3), [CP-004/US-3.AC-4](CP-004.md#us-3-ac-4), [CP-004/US-3.AC-5](CP-004.md#us-3-ac-5) | [COMP-6](#comp-6), [COMP-4](#comp-4): the pre-sign-up trigger ([D-3](#d-3)) |
| [CP-004/US-4.AC-1](CP-004.md#us-4-ac-1), [CP-004/US-4.AC-2](CP-004.md#us-4-ac-2) | [COMP-2](#comp-2), [COMP-3](#comp-3): the screens of §3.2 |
| [CP-004/US-4.AC-3](CP-004.md#us-4-ac-3), [CP-004/US-4.AC-4](CP-004.md#us-4-ac-4) | [COMP-1](#comp-1), [COMP-2](#comp-2), [COMP-3](#comp-3): ProviderCancelled and ProviderFailed (§3.1, [D-7](#d-7)) |
| [CP-004/US-4.AC-5](CP-004.md#us-4-ac-5) | [COMP-6](#comp-6): the trigger refuses an unverified provider email ([D-3](#d-3)); [COMP-1](#comp-1): shown as ProviderFailed |
| [CP-004/US-4.AC-6](CP-004.md#us-4-ac-6) | [COMP-6](#comp-6): the trigger refuses a password sign-up for a provider account's email; [COMP-1](#comp-1) maps it to AccountExists; Cognito's own check for a password account ([D-3](#d-3)) |
| [CP-004/US-4.AC-7](CP-004.md#us-4-ac-7) | [COMP-4](#comp-4): a provider user can't be reset by email, and the reset answer is the same for every email ([ARCH-001 §3.1](../../archive/fitness-tracker/ARCH-001.md#d-11); §13) |
| [CP-004/US-5.AC-1](CP-004.md#us-5-ac-1), [CP-004/US-5.AC-5](CP-004.md#us-5-ac-5) | [COMP-2](#comp-2), [COMP-3](#comp-3): the notice step (§3.2); leaving it signs out and, for an account that has not accepted, calls requestAccountDeletion so nothing of the user stays ([Q-5](#q-5)) |
| [CP-004/US-5.AC-6](CP-004.md#us-5-ac-6) | [COMP-8](#comp-8): the notice page ([D-10](#d-10)) |
| [CP-004/US-6.AC-3](CP-004.md#us-6-ac-3) (the part about Apple's apps) | [COMP-6](#comp-6): the revoker of [D-6](#d-6); a manual check (§10.2) |
| [CP-004/US-7.AC-3](CP-004.md#us-7-ac-3) | [COMP-6](#comp-6): a hidden address matches nothing ([D-3](#d-3)); the step's "Already have an account?" line warns first |

## 13. Risks
| Risk | Impact | Mitigation |
|---|---|---|
| The stored Apple token is missing or Apple refuses it at deletion (the store failed, Apple is down, the token was revoked in the Apple account) | The account is deleted but Apple's access stays ([CP-004/US-6.AC-5](CP-004.md#us-6-ac-5)) | `appleAccessRemoved: false` and the message of §3.2; a failed store never blocks a sign-in, so this case exists by design ([D-6](#d-6)) |
| Dev and prod share one Services ID ([D-6](#d-6)) | Deleting a dev account can also end the same person's Apple access in prod | Accepted: it is what the shared Services ID means; the privacy notice and the setup name it |
| AWS documentation was not read for this draft ([Q-8](#q-8)): the following are assumed and each is pinned by the first integration test of its task, with a blocking question if it fails: (1) a provider identity can be linked to a provider account that is its destination (Google, then Apple, same email); (2) the first sign-in after linking returns an error that a second authorize request fixes; (3) ListUsers filters `email` as typed and a mixed-case email still matches; (4) Google's `email_verified` can be mapped and reaches the trigger; (5) the Lite plan allows the pool domain and these providers; (6) a reset for an email that only a provider user has sends nothing; (7) a cancelled sign-in gives `access_denied` or `user_cancelled_authorize` | A task can't be finished as designed | The tasks of [COMP-4](#comp-4) and [COMP-6](#comp-6) start with these tests; for (1) the fallback is a question to the tech lead (the join of two providers is one AC, [CP-004/US-3.AC-5](CP-004.md#us-3-ac-5)) |
| A name in the Apple, Google or Cognito consoles differs from §10.1 | Sign-in fails with a provider error | The setup task's read-only checks and the first manual dev check; names are constants in `config.ts` |
| The prefix `fiare-prod-auth` is taken | The prod deploy of the domain fails | Step 6 of §10.1 checks it; a changed name goes into `config.ts` and the two consoles |
| A user is created at the first provider sign-in and never accepts the notice | An account with only an email and a provider id stays in the pool ([Q-5](#q-5)) | The step's "Log in with your email" deletes it; one that is abandoned stays and is asked again at the next sign-in; counted in the feedback report |
| Someone changes their account's `email` through Cognito's own API to a victim's address | A second account for that address | Not a join target while unverified ([D-3](#d-3)); no data of the victim is reachable |
| The stand-in's cap or Cognito's billing for OpenID Connect users differs from §11.2 | A few cents of cost | The cap fails loudly; Cost Explorer review after the first run |
| The iOS consent alert names the Cognito domain, not Fiare | Users may hesitate | Accepted; a custom domain is a later change ([D-2](#d-2)) |
| The new deletion body breaks old builds | Old builds can't delete | No public release exists ([D-5](#d-5)) |

## 14. Open questions
| ID | Question | Raised by | Affects | Status | Answer |
|---|---|---|---|---|---|
| <a id="q-1"></a>Q-1 | How does Fiare end Apple's access at deletion ([CP-004/US-6.AC-3](CP-004.md#us-6-ac-3))? Apple's revoke call needs a token that Apple gives to the one that exchanges the sign-in code, which here is Cognito, and as far as this draft could tell Cognito doesn't hand it on (the AWS documentation couldn't be read). Options: (1) the Apple user passes through Apple's page once more during deletion, so Fiare gets a fresh code and revokes (the ACs hold, but deletion gets an Apple step that [CP-004/US-6.AC-1](CP-004.md#us-6-ac-1) and [BRF-004/Q-5](BRF-004.md#q-5) didn't ask for: needs a new CP-004 version); (2) Fiare ends only its own side and every Apple user is told to remove Fiare in their Apple account settings, the message of [CP-004/US-6.AC-5](CP-004.md#us-6-ac-5) always (needs a new CP-004 version that drops the last clause of [CP-004/US-6.AC-3](CP-004.md#us-6-ac-3)); (3) first check, in the AWS documentation or a dev pool, whether Cognito can give Fiare Apple's tokens, and if it can, revoke with them (no CP change; the answer decides between this and 2). Recommendation: (3), then (2) if Cognito can't. Needs the tech lead (to check) and, for 1 or 2, the PM. | Architecture agent | [D-6](#d-6), [CP-004/US-6.AC-3](CP-004.md#us-6-ac-3), [CP-004/US-6.AC-5](CP-004.md#us-6-ac-5) | answered | 3 (Tiberiu Gradinariu, 2026-12-25) |
| <a id="q-2"></a>Q-2 | Which app clients does the provider flow use? | Architecture agent | [D-1](#d-1) | answered | Decided by the agent (to confirm): the existing mobile and web clients, with the code flow turned on and only providers as supported identity providers. Options: new clients for providers. Why: the API authorizer and the builds already know these client ids; an in-place update doesn't replace the pool. |
| <a id="q-3"></a>Q-3 | Is the confirmation word trimmed, or must it be exactly the five letters (in any capitalisation)? | Architecture agent | [D-5](#d-5), [CP-004/BR-6](CP-004.md#br-6) | answered | Decided by the agent (to confirm): compared as typed, any capitalisation, no trimming. Options: ignore spaces around it. Why: [CP-004/US-6.AC-2](CP-004.md#us-6-ac-2) refuses anything but the word, and a stray space is not stated as allowed. |
| <a id="q-4"></a>Q-4 | Which address does a mobile sign-in return to? | Architecture agent | [D-7](#d-7) | answered | Decided by the agent (to confirm): `fiare://auth/callback` on Android and iOS, the web address itself on the web. Options: app links and universal links. Why: no file to host per platform; PKCE protects the code. |
| <a id="q-5"></a>Q-5 | What happens to a provider account whose user never accepts the notice? | Architecture agent | [D-4](#d-4), [CP-004/US-5.AC-4](CP-004.md#us-5-ac-4), [CP-004/US-5.AC-5](CP-004.md#us-5-ac-5) | answered | Decided by the agent (to confirm): choosing "Log in with your email" deletes the account at once, through requestAccountDeletion, which works without the notice; an abandoned one stays and shows the step again at its next sign-in; no clean-up job. Options: a scheduled job that deletes unaccepted accounts after a day. Why: no AC asks for it, and it adds a component. |
| <a id="q-6"></a>Q-6 | How do automated tests sign in without Apple or Google accounts, and what does it cost? | Architecture agent | [D-8](#d-8), §11.2 | answered | Decided by the agent (to confirm): a dev-only OpenID Connect stand-in with a monthly cap of 45 distinct account ids, inside Cognito's 50 free. Options: tests only through synthetic trigger events; real test accounts. Why: only this runs the join, the notice step and the buttons through a real pool at $0. The PM approves the spend with §11.2. |
| <a id="q-7"></a>Q-7 | Which are the Cognito domain prefixes? | Architecture agent | [D-2](#d-2), §10.1 | answered | Decided by the agent (to confirm): `fiare-dev-auth` and `fiare-prod-auth`. Options: `fiare-dev`/`fiare`; a custom domain. Why: short, name the use, and are less likely to be taken; the setup checks them. |
| <a id="q-8"></a>Q-8 | The AWS documentation couldn't be read while drafting. How are the Cognito behaviours that the Brief's §8 doesn't cite, and the prices of §11, checked? | Architecture agent | §13, §11 | answered | Decided by the agent (to confirm): assume them as §13 lists, and pin each with the first integration test of its task, before anything is built on it; a failure is a blocking question on that task. Options: hold the draft until they are read. Why: a "no" changes one decision and comes back before the code depends on it. |
| <a id="q-9"></a>Q-9 | Can Cognito give Fiare the Apple tokens that the revoke call needs (the check chosen in [Q-1](#q-1))? Who runs it, and where is the result recorded? Options: (a) the tech lead reads the AWS documentation and tries in a dev pool with a real Apple test account, and records the result here; (b) the first task of [COMP-6](#comp-6) does it as a pinned integration test like those of §13. If yes, [D-6](#d-6) is filled in with the way to read the token and the revoker is built. If no, [Q-1](#q-1) falls back to option 2 (or 1), which needs a new CP-004 version and the PM. Recommendation: (a), before approval, because a no changes [CP-004/US-6.AC-3](CP-004.md#us-6-ac-3). | Architecture agent | [D-6](#d-6), [CP-004/US-6.AC-3](CP-004.md#us-6-ac-3), §12, §13 | answered | Yes. Checked on 2026-12-25 with a real Apple sign-in in a temporary Cognito pool (Lite plan, eu-central-1). The inbound federation trigger (LambdaConfig InboundFederation, V1_0) received refresh_token in request.attributes.tokenResponse. Apple's /auth/revoke answered 200, and the token was then refused with invalid_grant. Applied in [D-6](#d-6); needs CP-004 version 2 (approved). (Tiberiu Gradinariu, 2026-12-25) |

## 15. Approval checklist
- [ ] Decisions accepted (tech lead)
- [ ] Every Change proposal acceptance criterion covered (§6 operations + §12)
- [ ] §3.2 Screen texts complete: every screen the stories need, every control a user sees or a test finds (UI products)
- [ ] Every business rule and NFR has an implementation and verification (§7, §8)
- [ ] Cost estimate within the Change proposal's cost NFR
- [ ] §11.2 lists every paid service development and tests use, with its estimate and guard (PM approves the spend)
- [ ] Data files approved by their owner (e.g. PM for product content): none in this Architecture
- [ ] No open questions remain

## Changelog
| Version | Date | Author | Change |
|---|---|---|---|
| 1 | 2026-12-25 | AI (architecture agent) | Initial draft from CP-004 v1, as a delta on ARCH-001, ARCH-002 and ARCH-003; [Q-1](#q-1) (Apple's access at deletion) open |
