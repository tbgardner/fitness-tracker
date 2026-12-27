#!/usr/bin/env python3
"""Fails when a change would delete, replace or expose to deletion the data the product stores, or change the account-wide stack.

  npx cdk diff > diff.txt 2>&1; check-cdk-diff.py diff.txt [--approved sdlc/approved-infra-changes.txt] [--base <cdk.out>] [--stacks <stack> ...]

Reads the text of `cdk diff` over all stacks (the deployed stacks against this change). In a hands-off Brief (sdlc/run.yaml ->
autonomy) no human reads a change before it merges, and such a change can't be taken back by reverting it. It fails on:
- a table, user pool, bucket, key or secret that is removed, also when CloudFormation would leave it behind ("orphan"), or that is
  or may be replaced;
- a change to what protects it: DeletionPolicy, UpdateReplacePolicy, deletion protection, or a rule that expires its data;
- any difference in fitness-account (budgets and cost alarms);
- a stack that is missing from the text: then nothing was compared.
What the human approved is listed in the approved file, one `<stack> <logical id>` per line, `*` for a whole stack, with a comment
that says who and why. --base: the synthesized stacks of the branch the change goes into; what they don't have in a dev stack was put
there by another branch (dev-turn.sh) and is not removed by this change. --stacks: compare only these. No task or fast-lane change may edit that file (sdlc/scope.yaml -> protected). Exit code 1 on a finding."""
import argparse, json, os, re, sys

STACKS = ['fitness-dev-edge', 'fitness-dev', 'fitness-prod-edge', 'fitness-prod', 'fitness-account']
ACCOUNT = 'fitness-account'
STORES = re.compile(r'AWS::(DynamoDB::(Global)?Table|Cognito::UserPool|S3::Bucket|KMS::Key|SecretsManager::Secret)$')
RESOURCE = re.compile(r'^\[([-+~←→])\] (\S+::\S+) (.*)$')
GUARD = re.compile(r'\b(DeletionPolicy|UpdateReplacePolicy|DeletionProtection(?:Enabled)?|LifecycleConfiguration|TimeToLiveSpecification)\b')


def sections(text):
    """{stack: its lines} of a `cdk diff` output."""
    out, now = {}, None
    for line in re.sub(r'\x1b\[[0-9;]*m', '', text).splitlines():
        m = re.match(r'^Stack (\S+)', line)
        if m:
            now = out.setdefault(m.group(1), [])
        elif now is not None:
            now.append(line)
    return out


def resources(lines):
    """[(sign, type, logical id, what happens to it, the lines under it)]."""
    out = []
    for line in lines:
        m = RESOURCE.match(line)
        if m:
            words = m.group(3).split()
            fate = re.search(r'(destroy|orphan|replace|may be replaced)$', m.group(3))
            if fate:
                words = words[:-len(fate.group(1).split())]
            out.append((m.group(1), m.group(2), words[-1] if words else '?', fate.group(1) if fate else '', []))
        elif out and re.match(r'^\s+\S', line):
            out[-1][4].append(line)
    return out


def weakened(lines):
    """Names of changed properties that protect the data. A policy that becomes Retain protects more, not less."""
    found = []
    for i, line in enumerate(lines):
        m = GUARD.search(line)
        if m and re.search(r'\[[-+~]\]', line):
            after = next((l for l in lines[i + 1:i + 3] if '[+]' in l), '')
            if not (m.group(1).endswith('Policy') and re.search(r'\[\+\] Retain\w*$', after)):
                found.append(m.group(1))
    return sorted(set(found))


def in_base(folder):
    """{stack: its logical ids} of a synthesized app. Every stack has to be there: a missing one would excuse everything."""
    return {s: set(json.load(open(os.path.join(folder, f'{s}.template.json'), encoding='utf-8'))['Resources']) for s in STACKS}


def check(text, approved=(), base=None, stacks=STACKS):
    """(findings, approved findings) of a `cdk diff` output, each a line of text."""
    parts = sections(text)
    bad, fine = [], []

    def add(stack, rid, what):
        (fine if (stack, rid) in approved or (stack, '*') in approved else bad).append(f'{stack} {rid}: {what}')
    for s in stacks:
        if s not in parts:
            bad.append(f'{s}: not in the output of `cdk diff`, so nothing says what would change')
    for stack, lines in parts.items():
        same = any(l.startswith('There were no differences') for l in lines)
        found = resources(lines)
        if not same and not found and not any(re.match(r'^(Resources|Outputs|Parameters|Mappings|Conditions|Other Changes|IAM|Security)', l)
                                              for l in lines):
            bad.append(f'{stack}: its difference could not be read')
        if stack == ACCOUNT:
            for sign, type_, rid, fate, _ in found:
                add(stack, rid, f'[{sign}] {type_} {fate}'.rstrip() + ' in the account-wide stack')
            if not same and not found:
                add(stack, '*', 'the account-wide stack changes')
            continue
        for sign, type_, rid, fate, under in found:
            if not STORES.match(type_):
                continue
            if sign == '-' and base and stack.startswith('fitness-dev') and rid not in base[stack]:
                fine.append(f'{stack} {rid}: another branch put it there; the branch this goes into does not have it')
            elif sign == '-':
                add(stack, rid, f'{type_} is removed ({fate or "destroy"})')
            elif sign == '~' and (fate or any(re.search(r'requires replacement|may cause replacement', l) for l in under)):
                add(stack, rid, f'{type_} is replaced by a new, empty one ({fate or "replace"})')
            elif sign == '~' and weakened(under):
                add(stack, rid, f"{type_} changes what protects its data: {', '.join(weakened(under))}")
    return bad, fine


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument('diff')
    p.add_argument('--approved')
    p.add_argument('--base')
    p.add_argument('--stacks', nargs='+', default=STACKS)
    a = p.parse_args()
    approved = set()
    if a.approved and os.path.isfile(a.approved):
        for line in open(a.approved, encoding='utf-8'):
            words = line.split('#')[0].split()
            if len(words) == 2:
                approved.add(tuple(words))
            elif words:
                sys.exit(f'{a.approved}: expected "<stack> <logical id>", got: {line.strip()}')
    bad, fine = check(open(a.diff, encoding='utf-8').read(), approved, in_base(a.base) if a.base else None, a.stacks)
    for f in fine:
        print(f'fine: {f}')
    for f in bad:
        print(f'::error::{f}')
    if bad:
        sys.exit(f'{len(bad)} change(s) to stored data or the account-wide stack. Change the code so that they go away, or ask the tech '
                 f'lead, who approves one by adding it to sdlc/approved-infra-changes.txt in a change request of their own.')
    print('No stored data is deleted, replaced or less protected, and the account-wide stack stays as it is.')


if __name__ == '__main__':
    main()
