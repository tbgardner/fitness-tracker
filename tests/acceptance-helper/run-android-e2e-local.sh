#!/usr/bin/env bash
# Runs the Android e2e level (:acceptance-android and :acceptance-android-blackbox) on an emulator against the local stand-in, with no
# AWS account. See README.md.
#   tests/acceptance-helper/run-android-e2e-local.sh [Gradle arguments]...
# One class or test: -Pandroid.testInstrumentationRunnerArguments.class=<class>[#<test>] (only the module that has it runs tests).
#
# The app under test is the normal debug build: no code or manifest of its own for this run. It calls https addresses only, and the
# Cognito address is not configurable, so the emulator is set up instead, for this run only (nothing is written to its system):
#  - the Cognito host name leads to the emulator's own 127.0.0.1, and adb leads that to the stand-in on this machine;
#  - the stand-in's throwaway certificate is trusted, by the system for the app and by a start flag for Chrome (the Custom Tab).
# That needs an emulator image where `adb root` works: "Google APIs", not "Google Play".
#
# Environment (all optional): STANDIN_DELAY_MS, STANDIN_LOG_REQUESTS and the ports as for run-browser-e2e-local.sh; LOCAL_E2E_API (Android
# API level, default 34, the one of the post-deployment job); LOCAL_E2E_EMULATOR_PORT (default 5580); LOCAL_E2E_KEEP_EMULATOR=1 leaves
# the emulator on, and the next run uses it again.
# Exit code: 0 the tests ran (failing tests are in the results), anything else: they could not run.
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$root"

web_port="${STANDIN_WEB_PORT:-47620}"
cognito_port="${STANDIN_COGNITO_PORT:-47621}"
region="eu-central-1"
cognito_host="cognito-idp.$region.amazonaws.com"
api="${LOCAL_E2E_API:-34}"
emulator_port="${LOCAL_E2E_EMULATOR_PORT:-5580}"
avd="fiare-local-e2e-api$api"
work="$(mktemp -d)"
standin_pid=""
emulator_pid=""

fail() { echo "$1" >&2; exit 2; }

# 1. The Android SDK's tools and the emulator's image.
sdk=""
for candidate in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "$HOME/Library/Android/sdk" "$HOME/Android/Sdk"; do
  if [[ -n "$candidate" && -x "$candidate/platform-tools/adb" ]]; then sdk="$candidate"; break; fi
done
[[ -n "$sdk" ]] || fail "no Android SDK found: set ANDROID_HOME"
export ANDROID_HOME="$sdk" ANDROID_SERIAL="emulator-$emulator_port" ADB="$sdk/platform-tools/adb"
export PATH="$sdk/platform-tools:$PATH"

cleanup() {
  [[ -n "$standin_pid" ]] && kill "$standin_pid" 2>/dev/null || true
  if [[ -n "$emulator_pid" && "${LOCAL_E2E_KEEP_EMULATOR:-}" != 1 ]]; then
    "$ADB" emu kill >/dev/null 2>&1 || true
    kill "$emulator_pid" 2>/dev/null || true
  fi
  rm -rf "$work"
}
trap cleanup EXIT

case "$(uname -m)" in arm64 | aarch64) abi=arm64-v8a ;; *) abi=x86_64 ;; esac
image="system-images;android-$api;google_apis;$abi"
if [[ ! -d "$sdk/${image//;//}" ]]; then
  fail "the emulator image is not installed. Install it once: sdkmanager \"$image\""
fi

# 2. The app and the tests, built with the stand-in's addresses (as .github/scripts/dev-stack-properties.sh does for dev).
address="127.0.0.1:$cognito_port"
properties=(
  "-Pfitness.region=$region" "-Pfitness.userPoolId=${region}_StandIn" -Pfitness.appClientId=standin-mobile-client
  "-Pfitness.apiUrl=https://$address" "-Pfitness.webUrl=https://$address" "-Pfitness.authDomain=$address"
  -Pfitness.redirectUrl=fiare://auth/callback -Pfitness.testProviders=true "-Pacceptance.apiUrl=https://$address"
)
./gradlew -q :acceptance-helper-server:installDist :app:assembleDebug :acceptance-android:assembleDebug \
  :acceptance-android-blackbox:assembleDebug "${properties[@]}" || fail "the build failed"
# The earlier app of TST-007/TC-5.3.1 and TC-5.3.2, with the same addresses. Built once: the folder's name holds its commit and addresses.
earlier_key="$(.github/scripts/earlier-app.sh commit)-$(printf '%s ' "${properties[@]}" | openssl dgst -sha256 | awk '{ print substr($NF, 1, 16) }')"
earlier_app="$root/tests/acceptance-android-blackbox/build/earlier-app-local/$earlier_key"
.github/scripts/earlier-app.sh build "$earlier_app" -q "${properties[@]}" || fail "the build of the earlier app failed"

# 3. The stand-in, without a web app but with the pages of web/ (the apps open the privacy notice). The same time zone as the emulator: UTC, as in the post-deployment job.
TZ=UTC STANDIN_WEB_DIR="" STANDIN_PAGES_DIR="$root/web" STANDIN_WEB_PORT="$web_port" STANDIN_COGNITO_PORT="$cognito_port" STANDIN_CERTIFICATE_FILE="$work/standin.pem" \
  tests/acceptance-helper/server/build/install/acceptance-helper-server/bin/acceptance-standin >"$work/standin.log" 2>&1 &
standin_pid=$!
for _ in $(seq 1 60); do
  grep -q "standin ready" "$work/standin.log" && break
  kill -0 "$standin_pid" 2>/dev/null || { cat "$work/standin.log" >&2; fail "the stand-in did not start (is another one running?)"; }
  sleep 1
done
grep -q "standin ready" "$work/standin.log" || fail "the stand-in did not start in 60 s"

# 4. The emulator: its own AVD, so no other one is changed. One that is already on is used and stays on.
if [[ "$("$ADB" get-state 2>/dev/null || true)" != device ]]; then
  avds="$("$sdk/emulator/emulator" -list-avds)"
  if ! grep -qx "$avd" <<<"$avds"; then
    avdmanager=""
    for candidate in "$sdk"/cmdline-tools/*/bin/avdmanager; do [[ -x "$candidate" ]] && avdmanager="$candidate"; done
    [[ -n "$avdmanager" ]] || fail "avdmanager not found: install the SDK's command-line tools"
    echo no | "$avdmanager" create avd -n "$avd" -k "$image" -d pixel_2 >/dev/null || fail "the emulator could not be created"
  fi
  echo "Starting the emulator $avd."
  "$sdk/emulator/emulator" -avd "$avd" -port "$emulator_port" -timezone UTC -no-window -no-audio -no-boot-anim -no-snapshot \
    -camera-back none >"$work/emulator.log" 2>&1 &
  emulator_pid=$!
fi
booted=""
for _ in $(seq 1 180); do
  if [[ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r\n')" == 1 ]]; then booted=1; break; fi
  if [[ -n "$emulator_pid" ]] && ! kill -0 "$emulator_pid" 2>/dev/null; then
    tail -n 5 "$work/emulator.log" >&2
    fail "the emulator ended while it started"
  fi
  sleep 1
done
[[ -n "$booted" ]] || fail "the emulator did not start in 3 minutes"

"$ADB" root >/dev/null || true
"$ADB" wait-for-device
[[ "$("$ADB" shell id -u | tr -d '\r\n')" == 0 ]] || fail "adb root does not work on this emulator: it needs a \"Google APIs\" image"

# 5. The emulator's way to the stand-in. Mounts, not files: a restart of the emulator undoes them.
"$ADB" reverse tcp:443 "tcp:$cognito_port" >/dev/null
"$ADB" reverse "tcp:$cognito_port" "tcp:$cognito_port" >/dev/null
certificate="$(openssl x509 -subject_hash_old -noout -in "$work/standin.pem").0"
cat >"$work/setup.sh" <<'DEVICE'
set -e
host="$1"; certificate="$2"; from=/data/local/tmp/fiare-standin
# Each process group with its own mounts gets them: init (and the name resolver), and the zygotes, whose children the apps are.
spaces="1 $(pidof netd || true) $(pidof zygote64 || true) $(pidof zygote || true)"

printf '127.0.0.1 localhost\n::1 ip6-localhost\n127.0.0.1 %s\n' "$host" > $from/hosts
chmod 644 $from/hosts
chcon u:object_r:system_file:s0 $from/hosts

store=/apex/com.android.conscrypt/cacerts
[ -d $store ] || store=/system/etc/security/cacerts
if [ ! -d $from/cacerts ]; then
  mkdir $from/cacerts
  cp $store/* $from/cacerts/
fi
rm -f $from/cacerts/standin-*
# An earlier run's certificate has the same name and another key.
cp "$from/$certificate" $from/cacerts/
chmod 755 $from $from/cacerts
chmod 644 $from/cacerts/*
chcon -R u:object_r:system_security_cacerts_file:s0 $from/cacerts 2>/dev/null || chcon -R u:object_r:system_file:s0 $from/cacerts

# Not "-t <pid> -m": API 34's nsenter (toybox 0.8.9) reads that as process 0.
for pid in $spaces; do
  nsenter "--mount=/proc/$pid/ns/mnt" -- /system/bin/sh -c "
    grep -q ' /system/etc/hosts ' /proc/mounts || mount --bind $from/hosts /system/etc/hosts
    grep -q ' $store ' /proc/mounts && [ -f $store/$certificate ] || mount --bind $from/cacerts $store"
done
# Chrome reads this file on an emulator that is not a release build.
echo 'chrome --ignore-certificate-errors' > /data/local/tmp/chrome-command-line
chmod 644 /data/local/tmp/chrome-command-line
for setting in window_animation_scale transition_animation_scale animator_duration_scale; do settings put global $setting 0; done
DEVICE
"$ADB" shell mkdir -p /data/local/tmp/fiare-standin
"$ADB" push "$work/standin.pem" "/data/local/tmp/fiare-standin/$certificate" >/dev/null
"$ADB" push "$work/setup.sh" /data/local/tmp/fiare-standin/setup.sh >/dev/null
"$ADB" shell sh /data/local/tmp/fiare-standin/setup.sh "$cognito_host" "$certificate" || fail "the emulator could not be led to the stand-in"
# Never the real address: checked before a test runs.
ping="$("$ADB" shell ping -c 1 -W 1 "$cognito_host" 2>/dev/null || true)"
[[ "$ping" == *"(127.0.0.1)"* ]] || fail "$cognito_host does not lead to the stand-in"

# 6. The same script as in the post-deployment job. Results: tests/<module>/build/outputs/androidTest-results/connected/.
status=0
EARLIER_APP_APK="$earlier_app/earlier-app-debug.apk" .github/scripts/run-android-e2e.sh "${properties[@]}" "$@" || status=$?
# What the stand-in printed (its own errors only: an error's class, never an email, a code or a token).
sed -e '/standin ready/d' -e '/standin delay: none/d' "$work/standin.log" | sort | uniq -c | sed 's/^/stand-in: /' || true
echo "Results: tests/acceptance-android{,-blackbox}/build/outputs/androidTest-results/connected/ (screens: build/e2e-screens/)"
exit "$status"
