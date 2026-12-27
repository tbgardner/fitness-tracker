#!/usr/bin/env bash
# Script test of what splits the dev tests into parts: dev-tests-part.sh with a faked gate, and check-provider-tests.py on the
# repository and on broken copies of a small test tree.
set -uo pipefail
cd "$(dirname "$0")" || exit 1
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
fail=0
expect() { # <expected exit> <label> <command...>
  local want="$1" label="$2"; shift 2
  local out got; out="$("$@" 2>&1)"; got=$?
  if [ "$got" != "$want" ]; then echo "FAIL: $label: exit $got (want $want): $out"; fail=1; else echo "ok: $label"; fi
}

mkdir -p "$tmp/results" "$tmp/empty"
echo '<testsuite/>' > "$tmp/results/a.xml"
summary='PLAN-001: merged 3 tasks; required cases 4 passing, 1 not passing; pending 0'
gate() { # <exit code> <answer>
  { echo '#!/usr/bin/env bash'; echo "cat <<'TEXT'"; echo "$2"; echo TEXT; echo "exit $1"; } > "$tmp/gate.sh"
  chmod +x "$tmp/gate.sh"
}
# shellcheck disable=SC2317,SC2329  # called through expect
part() { GATE="$tmp/gate.sh" ./dev-tests-part.sh "$1" integration e2e; }
gate 0 "$summary"
expect 0 "every case passes" part "$tmp/results"
expect 1 "no results fail the part" part "$tmp/empty"
gate 1 "$summary
TC-1.1.1: required (implemented by TASK-1) and not passing: tc_1_1_1_x [fail]"
expect 1 "a failed required case fails the part" part "$tmp/results"
gate 1 "$summary
TC-1.1.1: required (implemented by TASK-1) and not passing: tc_1_1_1_x [pass]; tc_1_1_1_y [fail]"
expect 1 "one failed test of several fails the part" part "$tmp/results"
gate 1 "$summary
TC-1.1.1: required (implemented by TASK-1) but no test is named after it
TC-3.4.1: required (implemented by TASK-2) and not passing: tst_004_tc_3_4_1_x [skip]"
expect 0 "cases of another part and skipped ones are left to the gate" part "$tmp/results"
gate 1 "Traceback (most recent call last)"
expect 1 "a gate that breaks fails the part" part "$tmp/results"

tree() { # a fresh small test tree
  rm -rf "$tmp/t"; mkdir -p "$tmp/t/src/integration" "$tmp/t/src/e2eBrowser" "$tmp/t/src/e2eAndroid"
  printf '# list\nJoinTest\n' > "$tmp/t/provider-tests.txt"
  printf 'class JoinTest {\n    @Test\n    fun a() = signIn(StandInAccount())\n}\n' > "$tmp/t/src/integration/JoinTest.kt"
  printf '/** Not a StandIn test. */\nclass PlainTest {\n    @Test\n    fun a() = Unit\n}\n' > "$tmp/t/src/integration/PlainTest.kt"
}
expect 0 "the repository's provider tests are all listed" python3 -I ./check-provider-tests.py
tree
expect 0 "a small tree in order" python3 -I ./check-provider-tests.py "$tmp/t"
printf 'class NewTest {\n    @Test\n    fun a() = ProviderAccounts.fixed\n}\n' > "$tmp/t/src/e2eBrowser/NewTest.kt"
expect 1 "a provider test that isn't listed" python3 -I ./check-provider-tests.py "$tmp/t"
tree; echo GoneTest >> "$tmp/t/provider-tests.txt"
expect 1 "a listed class that doesn't exist" python3 -I ./check-provider-tests.py "$tmp/t"
tree; printf 'class SheetTest {\n    @Test\n    fun a() = ProviderSheet()\n}\n' > "$tmp/t/src/e2eAndroid/SheetTest.kt"
expect 1 "a provider test in the module that runs beside the others" python3 -I ./check-provider-tests.py "$tmp/t"
exit "$fail"
