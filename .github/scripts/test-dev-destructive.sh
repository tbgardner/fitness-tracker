#!/usr/bin/env bash
# Script test of dev-destructive-count.sh and check-dev-destructive-results.py (PLAN-004/TASK-38) against a faked aws and JUnit
# fixtures: the count is read first and the job stops with an error when fewer than 6 units are left of the cap of 45.
set -uo pipefail
cd "$(dirname "$0")" || exit 1
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
fail=0
mkdir "$tmp/bin"
cat > "$tmp/bin/aws" <<'FAKE'
#!/usr/bin/env bash
echo "$*" >> "$FAKE_CALLS"
case "$*" in
  *"TESTPROVIDER#2026-12"*) ;;
  *) echo "unexpected month: $*" >&2; exit 1 ;;
esac
if [ "$FAKE_COUNT" = unreadable ]; then echo "An error occurred (AccessDeniedException)" >&2; exit 254; fi
echo "$FAKE_COUNT"
FAKE
chmod +x "$tmp/bin/aws"
export PATH="$tmp/bin:$PATH" FAKE_CALLS="$tmp/calls" MONTH=2026-12

expect() { # <label> <count> <mode> <want exit>
  : > "$FAKE_CALLS"
  FAKE_COUNT="$2" ./dev-destructive-count.sh "$3" > "$tmp/out" 2>&1; got=$?
  if [ "$got" != "$4" ]; then echo "FAIL: $1 (exit $got, want $4)"; sed 's/^/    /' "$tmp/out"; fail=1; else echo "ok: $1"; fi
}
expect "40 of 45 used: 5 left, does not start" 40 check 1
grep -q '::error::Only 5 units' "$tmp/out" || { echo "FAIL: the error names the units left"; fail=1; }
expect "39 of 45 used: exactly 6 left, starts" 39 check 0
expect "none used: starts" 0 check 0
expect "45 of 45 used: does not start" 45 check 1
expect "more than the cap: does not start" 47 check 1
expect "count unreadable: does not start" unreadable check 1
expect "report after the run never fails (cap reached)" 45 report 0
expect "report after the run never fails (unreadable)" unreadable report 0
grep -q 'PK = :pk' "$FAKE_CALLS" || { echo "FAIL: the count is a query of the month's key"; fail=1; }

# The seven cases (check-dev-destructive-results.py): one JUnit file per test, as Gradle writes one per class.
names=(tst_004_tc_3_4_1_a tst_004_tc_3_4_2_b "tst_004_tc_5_5_1 the notice" tst_004_tc_6_3_2_c "tst_004_tc_6_4_1 deleting" tst_004_tc_6_5_1_d tst_004_tc_7_2_1_e)
mk() { # <dir> [<index of a test to change> <pass|skip|fail|missing>]
  rm -rf "$1"; mkdir -p "$1"
  local i state body
  for i in "${!names[@]}"; do
    state=pass; if [ "${2:-}" = "$i" ]; then state="$3"; fi
    case "$state" in
      missing) continue ;; pass) body='' ;; skip) body='<skipped/>' ;; fail) body='<failure message="x"/>' ;;
    esac
    printf '<testsuite><testcase name="%s">%s</testcase></testsuite>\n' "${names[$i]}" "$body" > "$1/r$i.xml"
  done
}
check() { # <label> <dir> <want exit>
  python3 -I check-dev-destructive-results.py "$2" > "$tmp/out" 2>&1; got=$?
  if [ "$got" != "$3" ]; then echo "FAIL: $1 (exit $got, want $3)"; sed 's/^/    /' "$tmp/out"; fail=1; else echo "ok: $1"; fi
}
mk "$tmp/r1";            check "all seven passed" "$tmp/r1" 0
mk "$tmp/r2" 3 skip;     check "a skipped case fails the job" "$tmp/r2" 1
mk "$tmp/r3" 6 fail;     check "a failed case fails the job" "$tmp/r3" 1
mk "$tmp/r4" 1 missing;  check "a case that did not run fails the job" "$tmp/r4" 1
mkdir "$tmp/r5";         check "no results fail the job" "$tmp/r5" 1

# The deploy job's results with those of the newest dev-destructive run added (add-dev-destructive-results.sh, a faked gh).
cat > "$tmp/bin/gh" <<'FAKE'
#!/usr/bin/env bash
case "$2" in
  */zip) cat "$FAKE_ZIP" ;;
  *) jq -r "$4" < "$FAKE_ARTIFACTS" ;;
esac
FAKE
chmod +x "$tmp/bin/gh"
export GITHUB_REPOSITORY=o/r FAKE_ZIP="$tmp/a.zip" FAKE_ARTIFACTS="$tmp/artifacts.json"
artifact() { printf '{"id":%s,"expired":%s,"created_at":"%s","workflow_run":{"id":1%s,"head_branch":"%s"}}' "$1" "$2" "$3" "$1" "$4"; }
printf '{"artifacts":[%s,%s,%s,%s]}' "$(artifact 1 false 2026-12-07T05:00:00Z main)" "$(artifact 2 false 2026-12-14T05:00:00Z main)" \
  "$(artifact 3 true 2026-12-21T05:00:00Z main)" "$(artifact 4 false 2026-12-22T05:00:00Z other)" > "$FAKE_ARTIFACTS"
added() { # <label> <folder of the dev-destructive results> <want exit of the check of the joined results>
  rm -rf "$tmp/deploy" "$FAKE_ZIP"; mk "$tmp/deploy"
  for f in "$tmp"/deploy/*.xml; do sed -i.bak 's#></testcase>#><skipped/></testcase>#' "$f"; rm "$f.bak"; done
  printf '<testsuite><testcase name="tc_1_1_1_other"><skipped/></testcase></testsuite>' > "$tmp/deploy/other.xml"
  (cd "$2" && zip -qr "$FAKE_ZIP" .)
  ./add-dev-destructive-results.sh "$tmp/deploy" > "$tmp/added" 2>&1 || { echo "FAIL: $1 (adding failed)"; cat "$tmp/added"; fail=1; }
  check "$1" "$tmp/deploy" "$3"
  grep -q '<skipped' "$tmp/deploy/other.xml" || { echo "FAIL: $1 (another skipped test was taken out)"; fail=1; }
}
added "deploy: all seven passed in the newest run" "$tmp/r1" 0
grep -q 'run 12, 2026-12-14' "$tmp/added" || { echo "FAIL: not the newest usable results of main"; cat "$tmp/added"; fail=1; }
added "deploy: a case skipped there fails" "$tmp/r2" 1
added "deploy: a case failed there fails" "$tmp/r3" 1
added "deploy: a case without a result there fails" "$tmp/r4" 1
echo '{"artifacts":[]}' > "$FAKE_ARTIFACTS"
added "deploy: no dev-destructive run yet fails" "$tmp/r1" 1

# The workflows: only dev-destructive.yml turns the new-user cases on, and it never names prod.
wf=../workflows
for f in deploy.yml release-matrix.yml nightly-ios-e2e.yml release.yml pr-pipeline.yml; do
  if grep -q 'ACCEPTANCE_DEV_DESTRUCTIVE\|tst_004_tc_\(3_4_1\|3_4_2\|5_5_1\|6_3_2\|6_4_1\|6_5_1\|7_2_1\)' "$wf/$f"; then
    echo "FAIL: $f runs or enables a dev-destructive case"; fail=1
  else echo "ok: $f runs none of the dev-destructive cases"; fi
done
d="$wf/dev-destructive.yml"
for c in 3_4_1 3_4_2 5_5_1 6_3_2 6_4_1 6_5_1 7_2_1; do
  grep -q "tst_004_tc_$c" "$d" || { echo "FAIL: dev-destructive.yml does not run TC-${c//_/.} by name"; fail=1; }
done
grep -q "environment: dev$" "$d" || { echo "FAIL: the job is not in the environment dev"; fail=1; }
if grep -qi 'environment: prod\|fitness-prod\|AWS_PROD' "$d"; then echo "FAIL: dev-destructive.yml names prod"; fail=1; else echo "ok: dev-destructive.yml never names prod"; fi
count_line="$(grep -n 'dev-destructive-count.sh check' "$d" | head -1 | cut -d: -f1)"
helper_line="$(grep -n 'start-acceptance-helper.sh' "$d" | head -1 | cut -d: -f1)"
tests_line="$(grep -n ':acceptance:jvmTest' "$d" | head -1 | cut -d: -f1)"
if [ -n "$count_line" ] && [ "$count_line" -lt "$helper_line" ] && [ "$count_line" -lt "$tests_line" ]; then echo "ok: the count is read before the tests"
else echo "FAIL: the count is not read before the helper and the tests"; fail=1; fi
# Every step that runs the tests and has `!cancelled()` (which replaces the default success()) must also need the count step's success.
bad="$(awk '
  function flush() { if (blk ~ /gradlew/ && blk ~ /Test/ && blk ~ /!cancelled\(\)/ && blk !~ /steps\.count\.outcome == .success./) n++; blk = "" }
  /^      - / { flush() }
  /^ *#/ { next }
  { blk = blk "\n" $0 }
  END { flush(); print n + 0 }' "$d")"
if [ "$bad" = 0 ] && grep -q 'id: count' "$d"; then echo "ok: no test step can run after the count step stopped the job"
else echo "FAIL: $bad test step(s) with !cancelled() do not need the count step's success"; fail=1; fi
grep -q 'add-dev-destructive-results.sh acceptance-results' "$wf/deploy.yml" || { echo "FAIL: deploy.yml adds no dev-destructive results"; fail=1; }
exit "$fail"
