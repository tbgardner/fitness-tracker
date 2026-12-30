#!/usr/bin/env bash
# Pull-request check for the configuration the deploy passes to the app builds (ARCH-004 §3.1, D-7; PLAN-004/TASK-14): runs
# bin/app-redirects.ts, stack-config.sh, dev-stack-properties.sh and release-prepare.sh on sample CDK outputs. No secrets.
# Run from the repository root, after `npm ci` in infra/.
set -euo pipefail

root="$(pwd)"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
fail() { echo "FAIL: $*" >&2; exit 1; }
has() { grep -qxF -- "$2" "$1" || fail "$1 lacks: $2"; }
lacks() { if grep -q -- "$2" "$1"; then fail "$1 has: $2"; fi; }

# What the deploy steps pick out of the CDK outputs for each stack (deploy.yml), sample values.
cat > "$work/dev-outputs.json" <<'J'
{"userPoolId": "eu-central-1_dev", "mobileAppClientId": "mobiledev", "webAppClientId": "webdev", "apiUrl": "https://api.dev.example.com/", "webAppUrl": "https://dev.example.com", "appUrl": "https://dev.example.com/app/", "authDomain": "auth.dev.example.com", "testProviderUrl": "https://stand-in.example.com/"}
J
cat > "$work/prod-outputs.json" <<'J'
{"userPoolId": "eu-central-1_prod", "mobileAppClientId": "mobileprod", "apiUrl": "https://api.example.com/", "webAppUrl": "https://example.com", "appUrl": "https://example.com/app/", "authDomain": "auth.example.com"}
J

# The redirect addresses (ARCH-004 D-7).
(cd infra && npx ts-node --prefer-ts-exts bin/app-redirects.ts dev) > "$work/redirects-dev.json"
[ "$(jq -r .webRedirectUrl "$work/redirects-dev.json")" = "https://dev.fiare.app/app/" ] || fail "dev web redirect"
[ "$(jq -r .mobileRedirectUrl "$work/redirects-dev.json")" = "fiare://auth/callback" ] || fail "mobile redirect"
(cd infra && npx ts-node --prefer-ts-exts bin/app-redirects.ts prod) | jq -e '.webRedirectUrl == "https://fiare.app/app/"' > /dev/null || fail "prod web redirect"
if (cd infra && npx ts-node --prefer-ts-exts bin/app-redirects.ts nowhere) 2> /dev/null; then fail "an unknown environment must fail"; fi

# The stack files.
.github/scripts/stack-config.sh dev "$work/dev-outputs.json" "$work/dev-stack.json"
.github/scripts/stack-config.sh prod "$work/prod-outputs.json" "$work/prod-stack.json"
jq -e '.authDomain == "auth.dev.example.com" and .testProviderUrl == "https://stand-in.example.com/" and .mobileRedirectUrl == "fiare://auth/callback" and .webRedirectUrl == "https://dev.fiare.app/app/" and .appUrl == "https://dev.example.com/app/" and .webAppUrl == "https://dev.example.com"' "$work/dev-stack.json" > /dev/null || fail "dev-stack.json"
jq -e '.authDomain == "auth.example.com" and .mobileRedirectUrl == "fiare://auth/callback" and .webRedirectUrl == "https://fiare.app/app/" and .appUrl == "https://example.com/app/" and (has("testProviderUrl") | not)' "$work/prod-stack.json" > /dev/null || fail "prod-stack.json"

# The dev apps under test: testProviders on.
.github/scripts/dev-stack-properties.sh "$work/dev-stack.json" > "$work/dev.properties"
has "$work/dev.properties" "-Pfitness.authDomain=auth.dev.example.com"
has "$work/dev.properties" "-Pfitness.redirectUrl=fiare://auth/callback"
has "$work/dev.properties" "-Pfitness.testProviders=true"
has "$work/dev.properties" "-Pacceptance.appUrl=https://dev.example.com/app/"
has "$work/dev.properties" "-Pfitness.webUrl=https://dev.example.com"
# An older stack file without appUrl: no appUrl setting (the tests' DevStack.APP_URL is then empty), the rest stays.
jq 'del(.appUrl)' "$work/dev-stack.json" > "$work/old-dev-stack.json"
.github/scripts/dev-stack-properties.sh "$work/old-dev-stack.json" > "$work/old-dev.properties"
lacks "$work/old-dev.properties" "acceptance.appUrl"
has "$work/old-dev.properties" "-Pfitness.webUrl=https://dev.example.com"

# The deployed dev web app: testProviders on, unless the run sets dev_web_real_providers (ARCH-004 §10). Prod's web build never has it.
[ "$(REAL_PROVIDERS='' .github/scripts/dev-web-properties.sh)" = "-Pfitness.testProviders=true" ] || fail "dev web build, input unset"
[ "$(REAL_PROVIDERS=false .github/scripts/dev-web-properties.sh)" = "-Pfitness.testProviders=true" ] || fail "dev web build, input false"
[ -z "$(REAL_PROVIDERS=true .github/scripts/dev-web-properties.sh)" ] || fail "dev web build with real providers must have no testProviders"
[ "$(grep -c 'fitness.testProviders' .github/workflows/deploy.yml)" = 0 ] || fail "deploy.yml sets testProviders outside dev-web-properties.sh"
grep -q 'bin/app-redirects.ts prod' .github/workflows/deploy.yml || fail "the prod web build step moved: update this check"
if sed -n '/app-redirects.ts prod/,/Upload the web app to prod/p' .github/workflows/deploy.yml | grep -q 'dev-web-properties\|testProviders'; then fail "the prod web build has testProviders"; fi

# The store builds: no testProviders, and the sign-in settings are required.
export GITHUB_REF_NAME=v1.2.3 GITHUB_RUN_NUMBER=7 GITHUB_ENV="$work/env" GITHUB_REPOSITORY=example/repo
HOME="$work/home" mkdir -p "$work/home"
HOME="$work/home" .github/scripts/release-prepare.sh gradle-properties "$work/prod-stack.json"
props="$work/home/.gradle/gradle.properties"
has "$props" "fitness.authDomain=auth.example.com"
has "$props" "fitness.redirectUrl=fiare://auth/callback"
lacks "$props" "testProviders"
jq 'del(.authDomain)' "$work/prod-stack.json" > "$work/old-prod-stack.json"
rm -rf "${work:?}/home"; mkdir -p "$work/home"
if HOME="$work/home" .github/scripts/release-prepare.sh gradle-properties "$work/old-prod-stack.json" 2> /dev/null; then fail "a prod stack file without authDomain must stop the release"; fi
cd "$root"
echo "stack configuration checks passed"
