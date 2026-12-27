#!/usr/bin/env python3
"""Checks that deploy.yml gates the prod job on the dev acceptance run (PLAN-003/TASK-15; CP-003/BR-3, US-6.AC-3; CON/P-14).

  check-deploy-gate.py structure <deploy.yml>          the jobs, their `needs`, and the one override
  check-deploy-gate.py decide <deploy.yml> <scenario>  evaluate the prod job's `if` for one scenario (JSON file)

A scenario is {"event": "workflow_dispatch", "ref": "refs/heads/main", "class": "code", "deploy_prod": true,
"override_reason": "", "results": {"deploy-dev": "success", "acceptance-dev": "success"}, "expect": true}.
`decide` prints `run` or `skip` and exits 0 when it equals `expect` (when given), else 1.
The expression evaluator knows only what deploy.yml uses: ! && || == != parentheses, strings, booleans, contexts, cancelled().
"""
import json
import re
import sys

import yaml

TOKEN = re.compile(r"\s*(?:(&&|\|\||==|!=|!|\(|\))|'((?:[^']|'')*)'|([A-Za-z_][\w.\-]*(?:\(\))?))")


def load_jobs(path):
    with open(path, encoding="utf-8") as f:
        doc = yaml.safe_load(f)
    return doc, doc["jobs"]


def tokenize(expr):
    pos, out = 0, []
    expr = expr.strip()
    while pos < len(expr):
        m = TOKEN.match(expr, pos)
        if not m:
            raise ValueError(f"cannot read expression at: {expr[pos:pos + 30]!r}")
        pos = m.end()
        if m.group(1):
            out.append(("op", m.group(1)))
        elif m.group(2) is not None:
            out.append(("str", m.group(2).replace("''", "'")))
        else:
            out.append(("name", m.group(3)))
    return out


def evaluate(expr, ctx):
    toks = tokenize(expr)
    i = 0

    def peek():
        return toks[i] if i < len(toks) else (None, None)

    def eat():
        nonlocal i
        i += 1
        return toks[i - 1]

    def truthy(v):
        return bool(v) and v != ""

    def primary():
        kind, val = eat()
        if kind == "op" and val == "(":
            v = or_()
            if eat() != ("op", ")"):
                raise ValueError("missing )")
            return v
        if kind == "op" and val == "!":
            return not truthy(primary())
        if kind == "str":
            return val
        if kind == "name":
            if val == "cancelled()":
                return False
            if val in ("true", "false"):
                return val == "true"
            if val not in ctx:
                raise ValueError(f"unknown context value {val}")
            return ctx[val]
        raise ValueError(f"unexpected {val}")

    def eq():
        v = primary()
        while peek() in (("op", "=="), ("op", "!=")):
            op = eat()[1]
            r = primary()
            same = (str(v).lower() == str(r).lower()) if isinstance(v, str) and isinstance(r, str) else v == r
            v = same if op == "==" else not same
        return v

    def and_():
        v = eq()
        while peek() == ("op", "&&"):
            eat()
            r = eq()
            v = r if truthy(v) else v
        return v

    def or_():
        v = and_()
        while peek() == ("op", "||"):
            eat()
            r = and_()
            v = v if truthy(v) else r
        return v

    result = or_()
    if i != len(toks):
        raise ValueError("trailing tokens")
    return truthy(result)


def needs_of(job):
    n = job.get("needs", [])
    return [n] if isinstance(n, str) else list(n)


def structure(path):
    errors = []
    doc, jobs = load_jobs(path)
    on = doc.get(True, doc.get("on"))  # PyYAML reads the key `on` as True
    inputs = (on.get("workflow_dispatch") or {}).get("inputs", {})
    if "override_reason" not in inputs:
        errors.append("workflow_dispatch has no override_reason input (the documented manual override)")
    # acceptance-dev-tests runs the dev tests, in parts; acceptance-dev judges their results
    prod, acc, dev = jobs.get("deploy-prod"), jobs.get("acceptance-dev"), jobs.get("deploy-dev")
    tests = jobs.get("acceptance-dev-tests")
    for name, job in (("deploy-prod", prod), ("acceptance-dev", acc), ("deploy-dev", dev), ("acceptance-dev-tests", tests)):
        if job is None:
            errors.append(f"job {name} is missing")
    if errors:
        return errors
    if "acceptance-dev" not in needs_of(prod):
        errors.append("deploy-prod does not need acceptance-dev")
    if "deploy-dev" not in needs_of(prod):
        errors.append("deploy-prod does not need deploy-dev")
    if "deploy-dev" not in needs_of(tests):
        errors.append("acceptance-dev-tests does not need deploy-dev (the tests must run against this run's deployment)")
    if "acceptance-dev-tests" not in needs_of(acc):
        errors.append("acceptance-dev does not need acceptance-dev-tests (it must judge this run's tests)")
    if not any("needs.acceptance-dev-tests.result != 'success'" in str(s.get("if", "")) and "exit 1" in str(s.get("run", ""))
               for s in acc.get("steps", [])):
        errors.append("acceptance-dev does not fail when a part of the tests did not succeed")
    cond = " ".join(str(prod.get("if", "")).split())
    if not cond:
        errors.append("deploy-prod has no condition")
    if "needs.acceptance-dev.result == 'success'" not in cond:
        errors.append("deploy-prod's condition does not require the success of acceptance-dev")
    if "needs.deploy-dev.result == 'success'" not in cond:
        errors.append("deploy-prod's condition does not require the success of deploy-dev")
    overrides = re.findall(r"inputs\.override_reason", cond)
    if len(overrides) != 1 or "inputs.override_reason != ''" not in cond:
        errors.append("the only override must be `inputs.override_reason != ''`")
    if "github.event_name == 'workflow_dispatch'" not in cond:
        errors.append("deploy-prod's condition does not limit prod to a manual run")
    if "success()" in cond and "needs.acceptance-dev" not in cond:
        errors.append("deploy-prod uses success() without naming acceptance-dev")
    for name, job in (("acceptance-dev", acc), ("deploy-dev", dev), ("acceptance-dev-tests", tests)):
        if job.get("continue-on-error"):
            errors.append(f"{name} has continue-on-error: its failure would not stop prod")
        for s in job.get("steps", []):
            if s.get("continue-on-error") and "acceptance-gate" in str(s.get("run", "")):
                errors.append("the acceptance gate step has continue-on-error")
    # the tests run against the dev stack of the same run: the dev-stack artifact is downloaded without run-id in a code run
    same_run = [s for s in tests.get("steps", []) if str(s.get("uses", "")).startswith("actions/download-artifact")
                and (s.get("with") or {}).get("name") == "dev-stack" and "run-id" not in (s.get("with") or {})]
    if not same_run:
        errors.append("acceptance-dev-tests does not download the dev-stack of this run")
    if not any("acceptance-gate.sh" in str(s.get("run", "")) for s in acc.get("steps", [])):
        errors.append("acceptance-dev does not run the acceptance gate")
    if not any("e2eBrowserTest" in str(s.get("run", "")) for s in tests.get("steps", [])):
        errors.append("acceptance-dev-tests does not run the e2e tests")
    return errors


def decide(path, scenario):
    _, jobs = load_jobs(path)
    s = scenario
    ctx = {
        "github.ref": s["ref"],
        "github.event_name": s["event"],
        "needs.changes.outputs.class": s["class"],
        "inputs.deploy_prod": s["deploy_prod"],
        "inputs.override_reason": s["override_reason"],
        # PLAN-004/TASK-14: the manual run that deploys dev's web app with the real providers; absent in older scenarios
        "inputs.dev_web_real_providers": s.get("dev_web_real_providers", False),
    }
    for job, result in s["results"].items():
        ctx[f"needs.{job}.result"] = result
    for job in needs_of(jobs["deploy-prod"]):
        ctx.setdefault(f"needs.{job}.result", "skipped")
    return "run" if evaluate(str(jobs["deploy-prod"]["if"]), ctx) else "skip"


def main(argv):
    if len(argv) >= 3 and argv[1] == "structure":
        errors = structure(argv[2])
        for e in errors:
            print(f"error: {e}")
        print("structure: ok" if not errors else f"structure: {len(errors)} error(s)")
        return 1 if errors else 0
    if len(argv) == 4 and argv[1] == "decide":
        with open(argv[3], encoding="utf-8") as f:
            scenario = json.load(f)
        got = decide(argv[2], scenario)
        print(got)
        want = scenario.get("expect")
        return 0 if want is None or got == want else 1
    print(__doc__)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv))
