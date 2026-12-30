#!/usr/bin/env bash
# PLAN-001/TASK-61: one command that starts the local stand-in and runs the browser e2e level against it. See README.md.
#   tests/acceptance-helper/run-browser-e2e-local.sh [--tests <gradle --tests filter>]...
# Anything after the script name goes to `./gradlew :acceptance:e2eBrowserTest`, e.g. --tests '*SignUpE2eTest*'.
#
# STANDIN_DELAY_MS=200-300 tests/acceptance-helper/run-browser-e2e-local.sh   (optional; a number "250" or a range "200-300", in ms)
#   The stand-in holds back every Cognito and API answer by that time (a random time in a range), so a control that moves when an
#   answer arrives late fails here as it does against dev. Not held back: the web app's own files, an OPTIONS preflight and the
#   helper. Not set or 0: no delay. Any other value stops the stand-in's start. See README.md.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$root"

web_port="${STANDIN_WEB_PORT:-47620}"
cognito_port="${STANDIN_COGNITO_PORT:-47621}"
www_port="${STANDIN_WWW_PORT:-47622}"
region="eu-central-1"
work="$(mktemp -d)"
standin_pid=""

cleanup() {
  [[ -n "$standin_pid" ]] && kill "$standin_pid" 2>/dev/null || true
  rm -rf "$work"
}
trap cleanup EXIT

# 1. The web app's local build (main's code), with the stand-in's addresses as its build configuration (app/build.gradle.kts).
#    The Cognito address is not configurable in the app: it calls https://cognito-idp.<region>.amazonaws.com/, which step 4 redirects.
./gradlew :app:wasmJsBrowserDistribution :acceptance-helper-server:installDist :acceptance:installPlaywrightBrowsers -q \
  "-Pfitness.region=$region" "-Pfitness.userPoolId=${region}_StandIn" -Pfitness.appClientId=standin-web-client \
  "-Pfitness.apiUrl=http://127.0.0.1:$web_port" "-Pfitness.webUrl=http://127.0.0.1:$web_port" \
  "-Pfitness.authDomain=127.0.0.1:$cognito_port" -Pfitness.testProviders=true

# 2. The stand-in: web app + pages of web/ + API + Cognito + acceptance helper, on 127.0.0.1 only. STANDIN_LAYOUT (home-page, the
#    default, or root-app) sets where the web app is served (PLAN-007/TASK-2). www.fiare.app, http and https, answers on its own port
#    with a redirect to the stand-in's web address (FLC-151).
STANDIN_WWW_REDIRECTS=own-origin STANDIN_WWW_PORT="$www_port" \
  STANDIN_PAGES_DIR="$root/web" STANDIN_WEB_DIR="$root/app/build/dist/wasmJs/productionExecutable" STANDIN_WEB_PORT="$web_port" STANDIN_COGNITO_PORT="$cognito_port" \
  tests/acceptance-helper/server/build/install/acceptance-helper-server/bin/acceptance-standin >"$work/standin.log" 2>&1 &
standin_pid=$!
for _ in $(seq 1 60); do
  grep -q "standin ready" "$work/standin.log" 2>/dev/null && break
  kill -0 "$standin_pid" 2>/dev/null || { cat "$work/standin.log"; echo "the stand-in did not start" >&2; exit 1; }
  sleep 1
done
grep -q "standin ready" "$work/standin.log" || { cat "$work/standin.log"; echo "the stand-in did not start in 60 s" >&2; exit 1; }

# 3. Playwright's headless Chromium, started through a wrapper that adds two flags: map the app's Cognito host to the stand-in and
#    accept its throwaway certificate. www.fiare.app leads to the stand-in's www port: the first rule that matches wins, so it comes
#    before the wildcard. The deployed app's other addresses lead nowhere, so no test of a local run can reach dev or prod. The tests and the app stay as they are. The real browser folder is mirrored with links.
real="${PLAYWRIGHT_BROWSERS_PATH:-}"
if [[ -z "$real" ]]; then
  case "$(uname -s)" in Darwin) real="$HOME/Library/Caches/ms-playwright" ;; *) real="$HOME/.cache/ms-playwright" ;; esac
fi
shim="$work/browsers"
mkdir -p "$shim"
for entry in "$real"/*; do
  name="$(basename "$entry")"
  if [[ "$name" == chromium_headless_shell-* ]]; then
    while IFS= read -r -d '' file; do
      rel="${file#"$entry"/}"
      mkdir -p "$shim/$name/$(dirname "$rel")"
      if [[ "$(basename "$rel")" == chrome-headless-shell ]]; then
        printf '#!/bin/sh\nexec "%s" "$@" --ignore-certificate-errors "--host-resolver-rules=MAP cognito-idp.*.amazonaws.com 127.0.0.1:%s, MAP www.fiare.app 127.0.0.1:%s, MAP *.fiare.app ~NOTFOUND, MAP fiare.app ~NOTFOUND"\n' \
          "$file" "$cognito_port" "$www_port" >"$shim/$name/$rel"
        chmod +x "$shim/$name/$rel"
      else
        ln -s "$file" "$shim/$name/$rel"
      fi
    done < <(find "$entry" \( -type f -o -type l \) -print0)
  else
    ln -s "$entry" "$shim/$name"
  fi
done

# 4. The browser e2e level against the stand-in. Test failures don't fail the build (check_cases.py gates the JUnit results), so the
#    results are in tests/acceptance/build/test-results/e2eBrowserTest/.
#    ACCEPTANCE_DEV_DESTRUCTIVE: the new-user cases, which on dev run only in their own job because each new user costs money, cost
#    nothing here. ACCEPTANCE_WWW_ADDRESSES: the rows of a case that open www.fiare.app, an address dev doesn't have (FLC-151).
status=0
ACCEPTANCE_DEV_DESTRUCTIVE=true ACCEPTANCE_WWW_ADDRESSES=true PLAYWRIGHT_BROWSERS_PATH="$shim" ./gradlew :acceptance:e2eBrowserTest -Pacceptance.standIn=true "-Pacceptance.webAppUrl=http://127.0.0.1:$web_port" "-Pacceptance.appUrl=http://127.0.0.1:$web_port/app/" \
  "-Pacceptance.apiUrl=http://127.0.0.1:$web_port" \
  "-Pacceptance.authDomain=127.0.0.1:$cognito_port" -Pacceptance.webAppClientId=standin-web-client "$@" || status=$?
# What the stand-in printed (its own errors only: an error's class, never an email, a code or a token).
sed '/standin ready/d' "$work/standin.log" | sort | uniq -c | sed 's/^/stand-in: /' || true
echo "Results: tests/acceptance/build/test-results/e2eBrowserTest/ (screenshots: tests/acceptance/build/e2e-artifacts/)"
exit "$status"
