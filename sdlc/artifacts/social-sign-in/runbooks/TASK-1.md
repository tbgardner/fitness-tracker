# PLAN-004/TASK-1 — runbook: Apple and Google records, the two secrets and the sign-in addresses

Executor: human (Tiberiu, PM and tech lead), `when: setup`: done before any agent starts. Depends on nothing.
Definition of done (PLAN-004): every Output below exists with exactly the name given; the `verify` commands of the task pass. The names come from ARCH-004 §10.1 and are used by the CDK, the apps and the tests.

## Steps
1. Apple Developer, Identifiers: create a **Services ID** `app.fiare.signin`, description "Fiare sign in". Turn on "Sign in with Apple" with primary App ID `io.github.tbgardner.fitness`, domains `auth.dev.fiare.app` and `auth.fiare.app`, return URLs `https://auth.dev.fiare.app/oauth2/idpresponse` and `https://auth.fiare.app/oauth2/idpresponse`. Remove any `amazoncognito.com` address. Set the description of the App ID `io.github.tbgardner.fitness` to `Fiare`.
2. Apple Developer, Keys: create a key named `Fiare Cognito` with "Sign in with Apple" on and that App ID. Download the `.p8` once; note the Key ID and the Team ID.
3. Apple Developer, Sign in with Apple for Email Communication: register the domains `fiare.app` and `mail.fiare.app`, and `no-reply@fiare.app` as an email source, until their status is verified (add the records Apple asks for in Route 53 if the existing ones are not enough). `mail.fiare.app` is the envelope sender (MAIL FROM) of Fiare's emails, and Apple's SPF check needs that exact domain registered.
4. Google Cloud: a project `Fiare`. OAuth consent screen: external, app name `Fiare`, user support email = the Google account that manages the project (Google accepts only that account or a Google Group it manages), developer contact `contact@fiare.app`, home page `https://fiare.app`, privacy policy `https://fiare.app/privacy`, authorised domain `fiare.app` and no other, scopes `openid` and `email`, **published to production**. An OAuth client of type Web application named `fiare-cognito`, with authorised redirect URIs `https://auth.dev.fiare.app/oauth2/idpresponse` and `https://auth.fiare.app/oauth2/idpresponse`. Remove any `amazoncognito.com` address: it would block Google's brand verification (TASK-40).
5. AWS Secrets Manager, eu-central-1, the product account: create `fiare/identity/google` = `{"clientId":"…","clientSecret":"…"}` and `fiare/identity/apple` = `{"servicesId":"app.fiare.signin","teamId":"…","keyId":"…","privateKey":"<the .p8 text>"}`. Do not paste a value into the repository, a pull request, a log or a chat.
6. Nothing to create in AWS for the two addresses: the code makes the certificates, the domains and the DNS records. The two last `verify` commands show that no other pool uses `auth.dev.fiare.app` or `auth.fiare.app`.
7. Run the `verify` commands of the task, then `sdlc/run confirm TASK-1`.

## Outputs
| What | Name | Where |
|---|---|---|
| Apple Services ID | `app.fiare.signin` | Apple Developer, shared by dev and prod |
| Apple key | `Fiare Cognito` (Key ID and Team ID in the secret) | Apple Developer |
| Apple email source | `no-reply@fiare.app`, with `fiare.app` and `mail.fiare.app`, verified | Apple Developer |
| Google project and OAuth client | `Fiare`, client `fiare-cognito`, consent screen published | Google Cloud |
| Google secret | `fiare/identity/google` (`clientId`, `clientSecret`) | Secrets Manager, eu-central-1 |
| Apple secret | `fiare/identity/apple` (`servicesId`, `teamId`, `keyId`, `privateKey`) | Secrets Manager, eu-central-1 |
| Redirect addresses | `https://auth.dev.fiare.app/oauth2/idpresponse`, `https://auth.fiare.app/oauth2/idpresponse`, and no `amazoncognito.com` address | Apple Developer (Services ID) and Google Cloud (client `fiare-cognito`) |
