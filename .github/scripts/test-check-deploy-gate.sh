#!/usr/bin/env bash
# Script test of the deploy workflow's gate (PLAN-003/TASK-15; TC-6.3.1, TC-6.3.2; CP-003/BR-3; CON/P-14): the prod job needs the dev
# acceptance job and its success; the one override is the manual input override_reason. Scenario fixtures are evaluated against
# deploy.yml's own condition; broken copies of deploy.yml must fail the structure check.
set -uo pipefail
cd "$(dirname "$0")" || exit 1
fx=fixtures/deploy-gate
wf=../workflows/deploy.yml
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
fail=0
expect() { # <expected exit> <label> <command...>
  local want="$1" label="$2"; shift 2
  local out got; out="$("$@" 2>&1)"; got=$?
  if [ "$got" != "$want" ]; then echo "FAIL: $label: exit $got (want $want): $out"; fail=1; else echo "ok: $label"; fi
}

expect 0 "deploy.yml passes the structure check" ./check-deploy-gate.py structure "$wf"
for s in "$fx"/*.json; do
  expect 0 "scenario $(basename "$s" .json)" ./check-deploy-gate.py decide "$wf" "$s"
done

# broken copies of the workflow
mutate() { # <name> <python expression on text t>
  python3 -I - "$wf" "$tmp/$1.yml" "$2" <<'PY'
import sys
src, dst, expr = sys.argv[1:4]
t = open(src, encoding="utf-8").read()
new = eval(expr)
if new == t:
    sys.exit("mutation changed nothing: " + expr)
open(dst, "w", encoding="utf-8").write(new)
PY
}
mutate no-needs "t.replace('needs: [changes, deploy-dev, acceptance-dev]', 'needs: [changes, deploy-dev]')" || fail=1
mutate no-success "t.replace(\"needs.acceptance-dev.result == 'success'\", \"needs.acceptance-dev.result != 'x'\")" || fail=1
mutate always-override "t.replace(\"|| (github.event_name == 'workflow_dispatch' && inputs.override_reason != ''))\", \"|| true)\")" || fail=1
mutate other-override "t.replace(\"inputs.override_reason != ''\", \"inputs.deploy_prod\", 1)" || fail=1
mutate acceptance-not-after-dev "t.replace('needs: [changes, deploy-dev]\n    # FLC-054: only in a manual run, which', 'needs: [changes]\n    # FLC-054: only in a manual run, which')" || fail=1
mutate continue-on-error "t.replace('    name: Acceptance tests against dev (integration, e2e)\n', '    name: Acceptance tests against dev (integration, e2e)\n    continue-on-error: true\n')" || fail=1
mutate gate-not-after-tests "t.replace('needs: [changes, deploy-dev, acceptance-dev-tests]', 'needs: [changes, deploy-dev]')" || fail=1
mutate failed-part-ignored "t.replace(\"needs.acceptance-dev-tests.result != 'success'\", \"needs.acceptance-dev-tests.result == 'x'\")" || fail=1
mutate tests-continue-on-error "t.replace('  acceptance-dev-tests:\n', '  acceptance-dev-tests:\n    continue-on-error: true\n')" || fail=1
for m in no-needs no-success always-override other-override acceptance-not-after-dev continue-on-error gate-not-after-tests \
  failed-part-ignored tests-continue-on-error; do
  [ -f "$tmp/$m.yml" ] && expect 1 "broken copy $m fails the structure check" ./check-deploy-gate.py structure "$tmp/$m.yml"
done
# a copy without the gate: the scenario of a failed dev test must then run prod, so the scenario check fails
[ -f "$tmp/always-override.yml" ] && expect 1 "always-override copy runs prod after failed tests" \
  ./check-deploy-gate.py decide "$tmp/always-override.yml" "$fx/TC-6.3.2-dev-tests-failed.json"
exit "$fail"
