---
id: ARCH-003
type: architecture
title: "Fiare — custom domain for the web app and account emails"
version: 1
status: approved
parents:
  - id: CP-003
    version: 1
contracts:
  - ARCH-003.openapi.yaml
data_files: []
ui_components: [COMP-2, COMP-3, COMP-8]
owner: "Tiberiu (tech lead)"
drafted_by: "AI (architecture agent)"
created: 2026-12-21
updated: 2026-12-21
approved_by: "Tiberiu (Tech Lead)"
approved_at: 2026-12-22
---

# Fiare — custom domain for the web app and account emails — Architecture

## 1. Summary
The domain `fiare.app`, registered in Route 53, points at what already runs: the two CloudFront distributions (`fiare.app`, `www.fiare.app`, `dev.fiare.app`) and the two HTTP APIs (`api.fiare.app`, `api.dev.fiare.app`). The apps take the new addresses through the stack outputs they are already built from. Prod account emails go out through Amazon SES in eu-central-1 as "Fiare" from `no-reply@fiare.app`. Mail to `contact@fiare.app` is received by SES in eu-central-1 and forwarded to the PM's mailbox by a small Lambda function. No API operation, data item or business rule of the apps changes. The added running cost is about $2.30 per month, within the $3 of [CP-003/NFR-3](CP-003.md#nfr-3).

## 2. Inputs and constraints
- Change proposal: CP-003 v1 (parent Brief BRF-002 v1). Brief constraints carried forward: AWS only, in CDK, through the existing pipeline and its prod approval; data and processing in eu-central-1; AWS running cost ≤ $10 / month including the domain fee; tests add no cost.
- **A delta on ARCH-001 v23 and ARCH-002 v6.** Neither is edited. Where this Architecture differs from ARCH-001 on the same item, ARCH-003 wins once approved: the CloudFront address of [COMP-8](#comp-8), the API Gateway address of [COMP-5](#comp-5), the CORS origin of ARCH-001 §9, and the built-in email sender of [COMP-9](#comp-9) (prod). Components keep their ARCH-001 IDs; [COMP-12](#comp-12) is new.
- The product constitution (CON v2) applies. [D-2](#d-2) records one exception to CON/P-8.
- Usage assumptions: those of ARCH-001 §2 (100 users). Email: at most 200 account emails and 50 messages to the contact address per month.
- **Not verified while drafting** (AWS documentation was not available to this run): that SES email receiving is offered in eu-central-1, and the prices of §11. [Q-8](#q-8) says how they are checked before anything is built on them.
- `.app` is on the browsers' HSTS preload list, so browsers never request `fiare.app` over plain HTTP. The servers still redirect or refuse HTTP, for other clients.

## 3. Components
| ID | Component | Responsibility | Technology |
|---|---|---|---|
| <a id="comp-2"></a>COMP-2 | Mobile app | Built with the new API and web addresses; the privacy-notice version constant | Compose Multiplatform |
| <a id="comp-3"></a>COMP-3 | Web app | The same, on the web | Compose Multiplatform for Web (Wasm) |
| <a id="comp-4"></a>COMP-4 | Identity | The prod user pool sends through SES as "Fiare" ([D-5](#d-5)) | Cognito user pool (CDK) |
| <a id="comp-5"></a>COMP-5 | API gateway | Custom domain name, its certificate and DNS records per environment; the `execute-api` endpoint is off ([D-4](#d-4)) | API Gateway HTTP API, ACM, Route 53 |
| <a id="comp-6"></a>COMP-6 | API service (backend module) | Holds the code of the mail forwarder function, package `mailforwarder` ([D-6](#d-6)). The API is unchanged | Kotlin/JVM 21 on Lambda |
| <a id="comp-8"></a>COMP-8 | Web hosting | Domain names, `www` redirect and DNS records of the distribution; the privacy notice's new contact and version | S3, CloudFront, CloudFront Functions, Route 53 |
| <a id="comp-9"></a>COMP-9 | Email | SES domain identity, DKIM, MAIL FROM, SPF and DMARC records; receiving and forwarding of the contact address. Prod stack only | Amazon SES, S3, Lambda, SSM Parameter Store (CDK) |
| <a id="comp-10"></a>COMP-10 | Observability & cost | One alarm on the forwarder's errors. The budgets are unchanged | CloudWatch |
| <a id="comp-11"></a>COMP-11 | Delivery | Address settings in `infra/lib/config.ts`, the edge stacks in the CDK app, `sdlc/scope.yaml`, the domain section of `infra/README.md`, the README | CDK, GitHub Actions |
| <a id="comp-12"></a>COMP-12 | Domain | The reference to the hosted zone and the CloudFront certificates. New: `infra/lib/domain/**`, `infra/test/domain/**`, added to `sdlc/scope.yaml` by the first task that needs them | Route 53, ACM (CDK) |

The mail construct lives in `infra/lib/identity/email/` ([COMP-9](#comp-9)'s paths); its tests in `infra/test/identity/`.

### 3.1 Public interfaces between components
**Addresses.** `infra/lib/config.ts` is the only place in the infrastructure with host names:

| Setting | dev | prod |
|---|---|---|
| Domain | `fiare.app` | `fiare.app` |
| Web host | `dev.fiare.app` | `fiare.app` (and `www.fiare.app`, redirect only) |
| API host | `api.dev.fiare.app` | `api.fiare.app` |
| Contact address | — | `contact@fiare.app` |
| Sender | — | `Fiare <no-reply@fiare.app>` |

It also holds the hosted zone id of `fiare.app`, which is not a secret.

**Stack outputs.** `ApiUrl` and `WebAppUrl` keep their names; their values become `https://<API host>` and `https://<web host>`. The deploy, release and nightly workflows and the test configuration read these outputs today, so they need no change.

**Forwarding address.** The PM's mailbox address is in the SSM parameter `/fiare/prod/contact-forward-to` (standard tier), written by hand. It is never in the repository, a template or a log.

### 3.2 Screen texts
Only the rows this change touches. Every other screen and word of ARCH-001 §3.2 and ARCH-002 §3.2 is unchanged.

| Screen | Control | Text |
|---|---|---|
| Sign-up | Privacy-notice checkbox | "I accept the privacy notice", unchanged |
| Sign-up | Privacy-notice link | "Read the notice", unchanged; it opens `<web address>/privacy`, on prod `https://fiare.app/privacy` |
| Privacy notice (web page `/privacy`) | Heading | "Privacy notice", unchanged |
| Privacy notice (web page `/privacy`) | Version line | "Version <yyyy-MM-dd>", for example "Version 2027-01-10"; the same date as the page's `privacy-notice-version` meta tag and `PRIVACY_NOTICE_VERSION` in the app ([D-8](#d-8)) |
| Privacy notice (web page `/privacy`) | Contact link | "contact@fiare.app", a `mailto:contact@fiare.app` link |

The account email is not a screen: its subject stays "Verify your new Fiare account" ([ARCH-002/D-9](../../archive/visual-refresh/ARCH-002.md#d-9)), its body stays as CP-001 has it, and its sender is "Fiare" `no-reply@fiare.app`.

## 4. Decisions

### <a id="d-1"></a>D-1: One hosted zone, each stack writes its own records
- **Decision:** Registering `fiare.app` in Route 53 creates its public hosted zone. The CDK app refers to it by id and name (`config.ts`) and never creates or deletes it. `fitness-dev` and its edge stack write only the records under `dev.fiare.app` and `api.dev.fiare.app`. `fitness-prod` and its edge stack write the records of `fiare.app`, `www.fiare.app`, `api.fiare.app` and every mail record. Nothing about the domain goes into `fitness-account`, because that stack deploys on every merge without the prod approval.
- **Alternatives:** A CDK-created zone (a second zone, and the registrar's name servers changed by hand); a delegated zone for `dev.fiare.app` (stronger separation, $0.50 / month more); a zone lookup at synth time (the pull-request synth then needs AWS access and a context file).
- **Consequences:** The domain must be registered, and the zone id committed, before the first task that touches DNS merges. The dev deploy role can technically write prod records in the shared zone; only reviewed code from `main` uses it.

### <a id="d-2"></a>D-2: CloudFront certificates in us-east-1 edge stacks
- exception_to: CON/P-8
- **Decision:** ACM certificates for CloudFront must be in us-east-1. Two new stacks, `fitness-dev-edge` and `fitness-prod-edge`, in us-east-1, hold one DNS-validated certificate each (prod: `fiare.app` with `www.fiare.app`; dev: `dev.fiare.app`). The environment stacks use them through CDK cross-region references. The API certificates are regional, in eu-central-1, in the environment stacks. The account gets `cdk bootstrap` in us-east-1 once, by hand. The exception: CON/P-8 says 100% of resources are in eu-central-1; the edge stacks, their cross-region reference helpers and the bootstrap resources are in us-east-1 and hold no user data.
- **Alternatives:** Certificates requested by hand in the us-east-1 console with their ARNs in `config.ts` (no bootstrap, but the ARN carries the account id, which the public repository must not print); the deprecated `DnsValidatedCertificate` construct (deprecated, and it too runs a helper function); no CloudFront, so no us-east-1 (replaces web hosting).
- **Consequences:** `infra/test/app.test.ts` changes: four stacks, and only the edge stacks outside eu-central-1, each with no data store of user data. The deploy and check roles already cover the us-east-1 bootstrap roles. `cdk deploy fitness-<env>` deploys the edge stack first, as its dependency. The tech lead approved the exception and the bootstrap ([Q-1](#q-1)).

### <a id="d-3"></a>D-3: One distribution serves the web address and redirects www
- **Decision:** Each distribution gets its web host as an alternate domain name with A and AAAA alias records. The prod distribution also gets `www.fiare.app`. The existing viewer-request function first checks the host: for `www.fiare.app` it answers 301 to `https://fiare.app` with the same path and query string, and otherwise does the `/privacy` rewrite as today. CloudFront's redirect-to-HTTPS stays, so `http://www.fiare.app/…` is redirected twice and keeps path and query. The `*.cloudfront.net` name keeps answering but is given to nobody, and its pages can't call the API (CORS).
- **Alternatives:** A second distribution with an S3 redirect bucket (keeps any query string byte for byte, but is one more bucket and distribution to run); serving the app on `www` too ([CP-003/US-1.AC-4](CP-003.md#us-1-ac-4) asks for a redirect).
- **Consequences:** The function rebuilds the query string from CloudFront's parsed form, without decoding or encoding it. A parameter without a value is written without `=`, and parameters with number-like names may come first. Unit tests run the function as the `/privacy` tests do.

### <a id="d-4"></a>D-4: API custom domains, and the execute-api endpoint off
- **Decision:** Each environment's HTTP API gets a custom domain name (`api.fiare.app`, `api.dev.fiare.app`) with a regional certificate (TLS 1.2), an API mapping of the `$default` stage and alias records, and `disableExecuteApiEndpoint`. CORS allows only the web address of the same environment. `ApiUrl` and `WebAppUrl` carry the new addresses (§3.1), so app code doesn't change to use them. HTTP APIs have no plain-HTTP listener.
- **Alternatives:** Keep `execute-api` answering (old internal-testing builds keep working, which [CP-003/Q-5](CP-003.md#q-5) doesn't require, and a build or test could still use it unnoticed); put the API under the web distribution as `fiare.app/api` (no second name, but changes paths, caching and CORS, and [BRF-002/Q-3](BRF-002.md#q-3) asks for an address on the domain).
- **Consequences:** Installed builds from before the move stop working. During the first deploy, the old web app calls the old address until the second upload of the same job (minutes, no users). Acceptance support code that looks for `execute-api` in request addresses must change in the Plan.

### <a id="d-5"></a>D-5: Prod account emails through SES, as "Fiare"
- **Decision:** The prod user pool uses `UserPoolEmail.withSES`: `fromEmail` `no-reply@fiare.app`, `fromName` "Fiare", region eu-central-1, verified domain `fiare.app`. Subject, body, code flow and triggers don't change. The dev user pool keeps its custom sender (the code catcher) and sends nothing. The switch is its own task, which starts only after AWS has granted SES production access; until then prod keeps Cognito's built-in sender.
- **Alternatives:** A custom email-sender trigger that sends through SES (full control, but a function, a KMS key and templates for what one setting does); keep Cognito's sender (no name and no domain: [CP-003/US-4](CP-003.md#us-4) fails).
- **Consequences:** The daily limit becomes the SES quota (NFR-2). SES problems now affect sign-up; rolling back is the previous setting. A CDK assertion test checks the prod `EmailConfiguration`, and that dev has none of it.

### <a id="d-6"></a>D-6: SES receiving and a forwarder function for the contact address
- **Decision:** An MX record of `fiare.app` points at SES inbound in eu-central-1. A receipt rule, with spam and virus scanning on and TLS required off (senders without TLS are still received), accepts only `contact@fiare.app`, stores the message under `inbound/` in a private, encrypted S3 bucket, and invokes a Kotlin Lambda function (backend module, package `mailforwarder`). The function sends the message on through SES to the address of `/fiare/prod/contact-forward-to`: From becomes `"<original sender> via Fiare" <contact@fiare.app>`, Reply-To the original sender (its own Reply-To if it has one), subject, body and attachments unchanged. It drops only messages whose virus verdict fails. It deletes the object after a successful send; a lifecycle rule deletes what is left after 14 days. It logs the SES message id and the outcome, never addresses, subjects or content. A CDK custom resource makes the rule set the account's active one.
- **Alternatives:** A mailbox service such as Amazon WorkMail (per-user monthly fee above the $3, and not offered in eu-central-1); an outside forwarder ([CP-003/Q-2](CP-003.md#q-2) rules it out); SNS email notification of the raw message (unreadable, and limited to 150 KB).
- **Consequences:** Mail to any other address at `fiare.app`, `no-reply` included, is rejected. Spam that SES marks is forwarded too, and the PM's mailbox filters it. SES allows one active rule set per region and account, so the account must have no other one (checked in the human task of [D-9](#d-9)). A send that keeps failing leaves the message in the bucket for 14 days and raises the alarm; `infra/README.md` says how to run it again.

### <a id="d-7"></a>D-7: Sender authentication records
- **Decision:** Easy DKIM (2048-bit) with its three CNAME records; custom MAIL FROM `mail.fiare.app` with the SES feedback MX and `v=spf1 include:amazonses.com -all`; `v=spf1 -all` on `fiare.app` itself; `_dmarc.fiare.app` `v=DMARC1; p=quarantine`, with no report address.
- **Alternatives:** DMARC `p=none` (passes the same checks but lets anyone's forgery through); no custom MAIL FROM (SPF passes for amazonses.com only and isn't aligned); `p=reject` (a later step, once mail is known to pass).
- **Consequences:** Only SES can send as the domain. Sending from the PM's mailbox as `contact@fiare.app` would fail DMARC; it is out of scope (CP-003 section 7).

### <a id="d-8"></a>D-8: Privacy notice: contact and version in one change
- **Decision:** One task changes `web/privacy/privacy.html` (both mentions of the contact: text and mail link become `contact@fiare.app`) and sets the version date, in the meta tag, the "Version" line and `PRIVACY_NOTICE_VERSION`, to the day the task writes the change. Nothing else in the notice changes. Accounts keep the version they accepted: no code compares versions.
- **Alternatives:** The date of the prod deployment (unknown when the code is written); a version the server hands to the apps (a new operation for a value that changes rarely).
- **Consequences:** The task runs after forwarding is shown to work ([D-9](#d-9)), so the published address works. Android and iOS builds made before the change still store the old date; prod store builds are made after it. The existing infra test keeps the page and the app equal.

### <a id="d-9"></a>D-9: Order of the work
- **Decision:** (1) Human: register `fiare.app` in Route 53 with auto-renew, bootstrap CDK in us-east-1, confirm that the SES console in Frankfurt offers email receiving and has no active rule set. (2) Domain, certificates, web and API addresses, proven on dev. (3) Mail identity, records and forwarding in the prod stack; the PM writes the SSM parameter before the prod deploy. (4) Human: request SES production access with the verified domain. (5) Switch the prod sender. (6) Privacy notice, after step 4 and a test message has arrived through the forwarder. (7) Human: the store listing fields.
- **Alternatives:** One change for everything (prod sign-up breaks while SES is in the sandbox).
- **Consequences:** Without production access SES sends only to verified addresses, so if AWS refuses or delays it, the sender ([CP-003/US-4](CP-003.md#us-4)), the forwarding and the new contact in the notice ([CP-003/US-3](CP-003.md#us-3)) wait. The web and API addresses don't.

## 5. Data model

### 5.1 Entities
No stored entity of the apps changes. CP-003's glossary terms are settings or AWS resources.

| Entity | Fields | Notes |
|---|---|---|
| Domain, Web address, Dev address, API address, Privacy-notice address, Contact address, Sender | host names and addresses | `config.ts` (§3.1) |
| Generated address | — | Given to nobody (BR-1) |
| Account email | sender, subject, body with code | Sent by Cognito through SES; not stored by the product |
| Contact message (in transit) | raw MIME message | S3 `inbound/<SES message id>`, deleted when forwarded, at most 14 days |

### 5.2 Storage design
DynamoDB is unchanged. New, in `fitness-prod`: one private S3 bucket (public access blocked, SSE-S3, TLS only, 14-day expiry, written by SES for this account's receipt rule only) and one SSM String parameter created by hand (§3.1).

### 5.3 Access patterns
No API read or write is added or changed.

| ID | Need | Implementation | Used by |
|---|---|---|---|
| <a id="ap-1"></a>AP-1 | Keep a received message until it is forwarded | SES receipt rule writes `inbound/<message id>`; the forwarder gets the object by that key and deletes it after sending | mail forwarder (no API operation) |
| <a id="ap-2"></a>AP-2 | Find the PM's mailbox | `ssm:GetParameter` on `/fiare/prod/contact-forward-to` | mail forwarder (no API operation) |

## 6. API contract
No operation is added, changed or removed. ARCH-003.openapi.yaml declares no path and records the two API addresses; ARCH-001.openapi.yaml (2.2.1) stays the contract. Its `servers` entry, and the copy `contracts/openapi.yaml`, still show the `execute-api` template: [Q-4](#q-4).

| Operation | Method and path | Main stories |
|---|---|---|
| None | — | — |

## 7. Business rule enforcement
| Rule | Implemented in | Enforced at |
|---|---|---|
| [CP-003/BR-1](CP-003.md#br-1) | [COMP-12](#comp-12), [COMP-5](#comp-5), [COMP-8](#comp-8): outputs carry domain addresses (§3.1); `execute-api` off ([D-4](#d-4)) | CDK assertion tests; the search and store-console check at acceptance |
| [CP-003/BR-2](CP-003.md#br-2) | Separate user pools, tables and APIs per environment as today; a host, certificate, CORS origin and app build per environment | CDK assertion tests (dev's CORS origin is `https://dev.fiare.app` only); e2e on dev |
| [CP-003/BR-3](CP-003.md#br-3) | The existing deploy pipeline: prod only after the dev acceptance tests of the same run, which use the `dev-stack.json` addresses (CON/P-14). The emergency run stays as CON/P-14 has it (TST-003/Q-1). Records that exist only in prod (`www`, mail) are outside the rule | Pipeline |

## 8. Non-functional requirements
| Requirement | How it is met | Verification |
|---|---|---|
| [CP-003/NFR-1](CP-003.md#nfr-1) | CloudFront redirect-to-HTTPS on every host; HTTP APIs are HTTPS only; ACM certificates for every name ([D-2](#d-2), [D-4](#d-4)) | HTTP and HTTPS requests to each address on dev and prod |
| [CP-003/NFR-2](CP-003.md#nfr-2) | SES production access ([D-9](#d-9) step 4); its initial quota is well above 1,000 a day | SES sending quota in the console; if it is lower, ask AWS to raise it |
| [CP-003/NFR-3](CP-003.md#nfr-3) | §11: about $2.30 / month | AWS bill review |
| [CP-003/NFR-4](CP-003.md#nfr-4) | DKIM, aligned SPF through MAIL FROM, DMARC ([D-7](#d-7)) | Headers of a real prod sign-up email |
| [CP-003/NFR-5](CP-003.md#nfr-5) | SES identity, receiving, bucket, function and parameter in eu-central-1; us-east-1 holds only certificates and their CDK helpers ([D-2](#d-2)) | CDK test on stack regions; infrastructure review |
| [CP-003/NFR-6](CP-003.md#nfr-6) | Tests add no paid use (§11.2); dev sends no email | Review of §11.2 |

CP-001's NFRs keep their rows in ARCH-001 §8: [CP-001/NFR-3](../../archive/fitness-tracker/CP-001.md#nfr-3), [CP-001/NFR-4](../../archive/fitness-tracker/CP-001.md#nfr-4) and [CP-001/NFR-6](../../archive/fitness-tracker/CP-001.md#nfr-6) are read by `check_architecture.py` as this proposal's; [D-2](#d-2) and §11 cover the first two, and no supported client changes.

## 9. Security
- The forwarder's role may only read and delete `inbound/*` of its bucket, read the one parameter, send through the `fiare.app` identity, and write its logs. It logs no address, subject or content (CI and function logs: ARCH-001 §9).
- The receipt rule accepts one recipient; SES can write to the bucket only for this account and rule. Attachments are never opened.
- Forwarded mail is shown as coming from the contact address, so the display name carries the original sender; header values copied from a message are encoded and stripped of line breaks, so a sender can't add headers.
- CORS allows one origin per environment. No new OIDC role or permission for GitHub.
- The domain is registered with registrar privacy protection, transfer lock and auto-renew on. The account that holds it is the product's AWS account.
- [COMP-4](#comp-4) and [COMP-9](#comp-9) changes are reviewed by a human (CON/P-13).

## 10. Environments and delivery
| Environment | Purpose | Deploys |
|---|---|---|
| dev | `dev.fiare.app`, `api.dev.fiare.app`; end-to-end tests run there; no mail resources | As ARCH-001 §10: `fitness-dev-edge`, then `fitness-dev` |
| prod | `fiare.app`, `www.fiare.app`, `api.fiare.app`, mail | As ARCH-001 §10: `fitness-prod-edge`, then `fitness-prod`, after the tech lead's approval |

No workflow logic changes (§3.1). The pull-request pipeline synthesises and diffs the edge stacks too. Rolling back is reverting the change and deploying; the domain, its zone and the SES identity's verification stay.

`infra/README.md` gets a "Domain" section, the runbook of [CP-003/US-5.AC-4](CP-003.md#us-5-ac-4): the renewal date and yearly fee (written after registration), that the monthly and daily cost alerts and the anomaly alert are expected to fire when the fee is billed, the forwarding parameter, and how to re-run a failed forward.

## 11. Cost estimate
### 11.1 Running cost
Added by this change. Prices are from memory and are confirmed in the AWS price pages before the domain is registered ([Q-8](#q-8)).

| Service | Assumption | Estimate / month |
|---|---|---|
| Route 53 domain `fiare.app` | $20 / year (checked 2026-12-21, BRF-002), spread over 12 months | $1.67 |
| Route 53 hosted zone | one zone; alias queries free, other queries few | $0.50 |
| SES sending and receiving | ≤ 200 account emails at $0.10 per 1,000; ≤ 50 received and forwarded | ≤ $0.05 |
| CloudWatch | one alarm | $0.10 |
| ACM, CloudFront Functions, Lambda, S3, SSM, API custom domains | free certificates and parameter; within free allowances or cents | ≤ $0.02 |
| **Added** | | **≈ $2.35**, within $3 ([CP-003/NFR-3](CP-003.md#nfr-3)); with 21% VAT ≈ $2.85 |
| **Product total** | ARCH-001 §11 ≈ $3–4 plus this | **≈ $5.40–6.35**, within $10 ([CP-001/NFR-4](../../archive/fitness-tracker/CP-001.md#nfr-4)) |

The yearly fee is billed in one month, so that month's bill can pass $10 ([CP-003/Q-6](CP-003.md#q-6)).

### 11.2 Paid services in development and tests
| Service | Used by | Billed unit, free allowance | Estimate per run / month | Guard |
|---|---|---|---|---|
| Cognito (dev) | The existing integration and end-to-end runs, now at the dev addresses | Monthly active user; 10,000 free | $0 | Fixed accounts (FLC-046) and the monthly sign-up cap (FLC-047), unchanged |
| API Gateway, Lambda, DynamoDB, CloudFront, KMS (dev) | The same runs; address checks of the Test design | Requests; as ARCH-001 §11 | No increase over today | Dev only; alias DNS queries are free; budgets and anomaly alert |
| HTTPS and HTTP requests to prod | [CP-003/NFR-1](CP-003.md#nfr-1) checks | Requests; CloudFront free allowance | < $0.01 | A few requests, no account and no data |
| SES (prod) | Manual acceptance only: real sign-up, new-code and reset emails and a contact-address test | $0.10 per 1,000 emails | ≤ 20 emails per acceptance, < $0.01 | By hand, never from an automated test or a pipeline job |
| Cognito (prod) | Manual acceptance sign-ups and log-ins | Monthly active user; 10,000 free | $0 (≤ 10 users) | By hand, never automated |

Registering the domain is not a test cost; it is the human task of [D-9](#d-9) step 1.

## 12. Acceptance criteria covered outside the API
| Acceptance criteria | Covered by |
|---|---|
| [CP-003/US-1.AC-1](CP-003.md#us-1-ac-1), [CP-003/US-1.AC-2](CP-003.md#us-1-ac-2), [CP-003/US-1.AC-3](CP-003.md#us-1-ac-3) | [COMP-8](#comp-8): alias, certificate, redirect to HTTPS ([D-2](#d-2), [D-3](#d-3)); [COMP-5](#comp-5): CORS for the web address ([D-4](#d-4)) |
| [CP-003/US-1.AC-4](CP-003.md#us-1-ac-4), [CP-003/US-1.AC-5](CP-003.md#us-1-ac-5) | [COMP-8](#comp-8): the `www` redirect ([D-3](#d-3)) |
| [CP-003/US-2.AC-1](CP-003.md#us-2-ac-1) | [COMP-8](#comp-8): `/privacy` rewrite on the web address ([D-3](#d-3)) |
| [CP-003/US-2.AC-2](CP-003.md#us-2-ac-2) | [COMP-2](#comp-2), [COMP-3](#comp-3): built with `WebAppUrl` = `https://fiare.app` (§3.1) |
| [CP-003/US-2.AC-3](CP-003.md#us-2-ac-3), [CP-003/US-3.AC-3](CP-003.md#us-3-ac-3) | The PM, in the Google Play Console and App Store Connect (human task, [D-9](#d-9) step 7) |
| [CP-003/US-3.AC-1](CP-003.md#us-3-ac-1) | [COMP-9](#comp-9), [COMP-6](#comp-6): MX, receipt rule and forwarder ([D-6](#d-6)); [COMP-10](#comp-10): its alarm |
| [CP-003/US-3.AC-2](CP-003.md#us-3-ac-2), [CP-003/US-3.AC-4](CP-003.md#us-3-ac-4) | [COMP-8](#comp-8): the privacy page; [COMP-2](#comp-2), [COMP-3](#comp-3): the version constant ([D-8](#d-8)) |
| [CP-003/US-3.AC-5](CP-003.md#us-3-ac-5) | No code compares versions ([D-8](#d-8)); [COMP-4](#comp-4) keeps the stored attribute |
| [CP-003/US-4.AC-1](CP-003.md#us-4-ac-1), [CP-003/US-4.AC-2](CP-003.md#us-4-ac-2) | [COMP-4](#comp-4): SES sender ([D-5](#d-5)); [COMP-9](#comp-9): identity and records ([D-7](#d-7)); the human request for production access |
| [CP-003/US-5.AC-1](CP-003.md#us-5-ac-1) | The PM, registering the domain (human task, [D-9](#d-9) step 1) |
| [CP-003/US-5.AC-2](CP-003.md#us-5-ac-2) | [COMP-12](#comp-12), [COMP-5](#comp-5): DNS-validated ACM certificates in use, which renew by themselves ([D-2](#d-2), [D-4](#d-4)) |
| [CP-003/US-5.AC-3](CP-003.md#us-5-ac-3) | [COMP-10](#comp-10): the existing account budgets have no cost filter, so they count the registrar, Route 53 and SES charges; unchanged |
| [CP-003/US-5.AC-4](CP-003.md#us-5-ac-4) | [COMP-11](#comp-11): the "Domain" section of `infra/README.md` (§10) |
| [CP-003/US-6.AC-1](CP-003.md#us-6-ac-1), [CP-003/US-6.AC-2](CP-003.md#us-6-ac-2) | [COMP-8](#comp-8), [COMP-5](#comp-5): dev's own host, pool and API ([D-3](#d-3), [D-4](#d-4)) |
| [CP-003/US-6.AC-3](CP-003.md#us-6-ac-3) | [COMP-11](#comp-11): the deploy pipeline (§7, BR-3) |
| [CP-003/US-7.AC-1](CP-003.md#us-7-ac-1), [CP-003/US-7.AC-2](CP-003.md#us-7-ac-2) | [COMP-2](#comp-2), [COMP-3](#comp-3): built with `ApiUrl` (§3.1); [COMP-5](#comp-5): the API domains ([D-4](#d-4)) |
| [CP-003/US-7.AC-3](CP-003.md#us-7-ac-3) | [COMP-11](#comp-11) and the owners of the files: the README names `https://fiare.app`; generated addresses leave the comments in `app/build.gradle.kts`, `infra/lib/web-hosting/` and `shared/.../FitnessApiClient.kt`; `contracts/openapi.yaml` and `ROADMAP.md` by the fast-lane change of [Q-4](#q-4) |
| [CP-002/US-9.AC-3](../../archive/visual-refresh/CP-002.md#us-9-ac-3) (`check_architecture.py` reads it as `CP-003/US-9.AC-3`: [CP-003/US-4.AC-1](CP-003.md#us-4-ac-1) cites it) | [COMP-4](#comp-4): the subject is unchanged |
| [CP-002/US-9.AC-5](../../archive/visual-refresh/CP-002.md#us-9-ac-5) (read as `CP-003/US-9.AC-5`; superseded by [CP-003/US-4.AC-1](CP-003.md#us-4-ac-1)) | Replaced by [D-5](#d-5) |

## 13. Risks
| Risk | Impact | Mitigation |
|---|---|---|
| SES receiving is not offered in eu-central-1 as assumed | [D-6](#d-6) can't be built | Checked first, in the human task of [D-9](#d-9) step 1; a blocking question if not |
| AWS refuses or delays SES production access | [CP-003/US-4](CP-003.md#us-4) and the contact address ([CP-003/US-3](CP-003.md#us-3)) wait: in the sandbox SES sends only to verified addresses | Prod keeps Cognito's sender ([D-5](#d-5)) and the notice keeps today's contact; request access early |
| SES bounces or complaints get the account's sending paused | No sign-up codes | Account-level suppression list (SES default); roll back [D-5](#d-5) |
| A very large message to the contact address exceeds SES's limits once re-sent | Not forwarded; stays 14 days, alarm | Ordinary providers cap below the limit; re-send by hand |
| The first prod deploy waits on certificate validation | The deploy job times out (60 minutes) | The zone is delegated at registration, so validation takes minutes; re-run |
| Acceptance support code filters on `execute-api` and the CloudFront address | End-to-end tests fail for an unrelated reason | The Plan updates the harness before the addresses change on dev |
| The domain lapses | Every address stops | Auto-renew; renewal date in the runbook |
| The privacy notice still calls the product "Fitness tracker" | Looks inconsistent with "Fiare" | Out of scope (CP-003 section 7); noted for the PM |

## 14. Open questions
| ID | Question | Raised by | Affects | Status | Answer |
|---|---|---|---|---|---|
| <a id="q-1"></a>Q-1 | CloudFront certificates must be in us-east-1. Do you approve the exception to CON/P-8 (100% of resources in eu-central-1) and `cdk bootstrap` of us-east-1 in the product's account? Options: (a) yes, edge stacks with certificates only, and their CDK helpers ([D-2](#d-2)); (b) no bootstrap: certificates requested by hand in us-east-1, their ids given to the deploy jobs as GitHub environment variables. Recommendation: (a). No user data is outside eu-central-1 either way ([CP-003/NFR-5](CP-003.md#nfr-5)). | Architecture agent | [D-2](#d-2), [COMP-12](#comp-12), [CP-003/NFR-5](CP-003.md#nfr-5) | answered | (a): yes, edge stacks with certificates only, and their CDK helpers ([D-2](#d-2)) (Tiberiu Gradinariu, 2026-12-21) |
| <a id="q-2"></a>Q-2 | Which are the API addresses? | Architecture agent | [D-4](#d-4) | answered | Decided by the agent (to confirm): `api.fiare.app` and `api.dev.fiare.app`. Options: `api-dev.fiare.app` for dev; a path under the web address. Why: everything of dev sits under `dev.fiare.app`. |
| <a id="q-3"></a>Q-3 | Which is the contact address, and which mail service receives it? | Architecture agent | [D-6](#d-6) | answered | Decided by the agent (to confirm): `contact@fiare.app`, SES receiving with a forwarder function; only virus-flagged mail is dropped. Options: `privacy@` or `hello@`; a paid mailbox service. Why: it serves data requests and store visitors alike, stays in eu-central-1 and costs cents. |
| <a id="q-4"></a>Q-4 | `contracts/openapi.yaml`, a copy of the approved ARCH-001.openapi.yaml, names the `https://{apiId}.execute-api…` template as the server, and `ROADMAP.md` names `*.cloudfront.net`. The search of [CP-003/US-7.AC-3](CP-003.md#us-7-ac-3) would find both, and a Plan task may change neither file's source. How are they changed? Options: (a) one fast-lane maintenance change: the `servers` entry of ARCH-001.openapi.yaml becomes `https://api.fiare.app`, copied to `contracts/`, and the ROADMAP item is updated; (b) leave them: a `{apiId}` template is not a generated address. | Architecture agent | [CP-003/US-7.AC-3](CP-003.md#us-7-ac-3) | answered | Decided by the agent (to confirm): (a), before acceptance. Options: (a), (b). Why: the file would otherwise document an address that no longer answers. A full new contract in ARCH-003 would replace the coverage that CP-001's operations carry. |
| <a id="q-5"></a>Q-5 | Is the `execute-api` endpoint switched off? | Architecture agent | [D-4](#d-4) | answered | Decided by the agent (to confirm): yes, in dev and prod. Options: leave it on. Why: [CP-003/Q-5](CP-003.md#q-5) allows it, and nothing can then depend on a generated address unnoticed. |
| <a id="q-6"></a>Q-6 | Which DMARC policy? | Architecture agent | [D-7](#d-7) | answered | Decided by the agent (to confirm): `p=quarantine`, no report address. Options: `none`, `reject`. Why: SES is the only sender. |
| <a id="q-7"></a>Q-7 | Which date is the notice's new version? | Architecture agent | [D-8](#d-8) | answered | Decided by the agent (to confirm): the day the task writes the change. Options: the prod deployment day. Why: it is known when the page, the app and the tests are written. |
| <a id="q-8"></a>Q-8 | AWS documentation could not be read while drafting. Is SES email receiving offered in eu-central-1, and are the prices of §11 current? | Architecture agent | [D-6](#d-6), §11 | answered | Decided by the agent (to confirm): assume yes, and check both in the first human task, before the domain is registered and before any code. Options: hold the draft until checked. Why: a "no" changes only [D-6](#d-6) and comes back as a blocking question before anything is built. |

## 15. Approval checklist
- [x] Decisions accepted (tech lead)
- [x] Every Change proposal acceptance criterion covered (§6 operations + §12)
- [x] §3.2 Screen texts complete: every screen the stories need, every control a user sees or a test finds (UI products)
- [x] Every business rule and NFR has an implementation and verification (§7, §8)
- [x] Cost estimate within the Change proposal's cost NFR
- [x] §11.2 lists every paid service development and tests use, with its estimate and guard (PM approves the spend)
- [x] Data files approved by their owner (e.g. PM for product content): none in this Architecture
- [x] No open questions remain

## Changelog
| Version | Date | Author | Change |
|---|---|---|---|
| 1 | 2026-12-21 | AI (architecture agent) | Initial draft from CP-003 v1, as a delta on ARCH-001 v23 and ARCH-002 v6; [Q-1](#q-1) (us-east-1 and the CON/P-8 exception) open |
