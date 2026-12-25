# PLAN-004/TASK-1 — runbook: Apple and Google records, the two secrets and the Cognito domain names

Executor: human (Tiberiu, PM and tech lead), `when: setup`: done before any agent starts. Depends on nothing.
Definition of done (PLAN-004): every Output below exists with exactly the name given; the `verify` commands of the task pass. The names come from ARCH-004 §10.1 and are used by the CDK, the apps and the tests.

## Steps
1. Apple Developer, Identifiers: create a **Services ID** `app.fiare.signin`, description "Fiare sign in". Turn on "Sign in with Apple" with primary App ID `io.github.tbgardner.fitness`, domains `fiare-dev-auth.auth.eu-central-1.amazoncognito.com` and `fiare-prod-auth.auth.eu-central-1.amazoncognito.com`, return URLs `https://fiare-dev-auth.auth.eu-central-1.amazoncognito.com/oauth2/idpresponse` and `https://fiare-prod-auth.auth.eu-central-1.amazoncognito.com/oauth2/idpresponse`. Set the description of the App ID `io.github.tbgardner.fitness` to `Fiare`.
2. Apple Developer, Keys: create a key named `Fiare Cognito` with "Sign in with Apple" on and that App ID. Download the `.p8` once; note the Key ID and the Team ID.
3. Apple Developer, Sign in with Apple for Email Communication: register `fiare.app` with `no-reply@fiare.app` as an email source until its status is verified (add the records Apple asks for in Route 53 if the existing ones are not enough).
4. Google Cloud: a project `Fiare`. OAuth consent screen: external, app name `Fiare`, support and developer contact `contact@fiare.app`, home page `https://fiare.app`, privacy policy `https://fiare.app/privacy`, authorised domain `fiare.app`, scopes `openid` and `email`, **published to production**. An OAuth client of type Web application named `fiare-cognito`, with authorised redirect URIs `https://fiare-dev-auth.auth.eu-central-1.amazoncognito.com/oauth2/idpresponse` and `https://fiare-prod-auth.auth.eu-central-1.amazoncognito.com/oauth2/idpresponse`.
5. AWS Secrets Manager, eu-central-1, the product account: create `fiare/identity/google` = `{"clientId":"…","clientSecret":"…"}` and `fiare/identity/apple` = `{"servicesId":"app.fiare.signin","teamId":"…","keyId":"…","privateKey":"<the .p8 text>"}`. Do not paste a value into the repository, a pull request, a log or a chat.
6. Check that the prefixes `fiare-dev-auth` and `fiare-prod-auth` are free (the two last `verify` commands). If one is taken, pick another, write it in the Outputs table and in both consoles, and tell the tech lead: `infra/lib/config.ts` takes it from the table.
7. Run the `verify` commands of the task, then `sdlc/run confirm TASK-1`.

## Outputs
| What | Name | Where |
|---|---|---|
| Apple Services ID | `app.fiare.signin` | Apple Developer, shared by dev and prod |
| Apple key | `Fiare Cognito` (Key ID and Team ID in the secret) | Apple Developer |
| Apple email source | `no-reply@fiare.app` on `fiare.app`, verified | Apple Developer |
| Google project and OAuth client | `Fiare`, client `fiare-cognito`, consent screen published | Google Cloud |
| Google secret | `fiare/identity/google` (`clientId`, `clientSecret`) | Secrets Manager, eu-central-1 |
| Apple secret | `fiare/identity/apple` (`servicesId`, `teamId`, `keyId`, `privateKey`) | Secrets Manager, eu-central-1 |
| Cognito domain prefixes | `fiare-dev-auth`, `fiare-prod-auth` (or the changed names), free before the first deploy | eu-central-1 |
