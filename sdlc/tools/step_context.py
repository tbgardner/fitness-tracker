"""Build the context packet for a step agent of steps 2–4 (proposal, architecture, test-design, planning): what `sdlc/run draft`
gives the agent that drafts a Brief's next artifact (autonomous run mode, sdlc/design/autonomy.md).
Usage: step_context.py <proposal|architecture|test-design|plan> <BRF-NNN> --target <ID> [--part cases|strategy]
                       [--parents ID ...] [--autonomous] [--findings FILE] [-o packet.md]
The packet inlines, in order: the shared rules, the step's role card, its template, the conventions, the constitution,
the Brief and the step's parents; it names the related Briefs' approved artifacts for the agent to read as needed.
Deterministic: the same files give byte-identical output. Prints `packet_hash <sha256>`. Exit code 1 if an input is
missing or a parent isn't approved."""
import argparse, hashlib, os, sys
from sdlc_lib import find_root, find_artifact, front_matter
import yaml

CARD = {'proposal': 'proposal', 'architecture': 'architecture', 'test-design': 'test-design', 'plan': 'planning'}
TEMPLATE = {'proposal': 'proposal.md', 'architecture': 'architecture.md', 'test-design': 'test.yaml', 'plan': 'plan.yaml'}
FILES = {'proposal': '{id}.md', 'architecture': '{id}.md, {id}.openapi.yaml and any data files {id}-<name>.yaml',
         'test-design': '{id}.yaml', 'plan': '{id}.yaml (then run `python3 sdlc/tools/render_plan.py <path>` for {id}.view.md)'}
QUESTIONS_SUPERVISED = """Open questions: anything you can't trace to the Brief, a parent or an answer goes into the artifact's
Open questions with the options you see, status `open` (conventions §4, "ask, don't guess"). A human answers them at
the gate."""
QUESTIONS_AUTONOMOUS = """Open questions (autonomous run mode: no human answers questions before this artifact's gate):
- If a standing answer matches (`sdlc/agents/_shared.md` §2a, or §8 of the constitution), apply it.
- Otherwise, if the question can be decided within the Brief and the approved parents, choose the option you recommend,
  write it into the artifact, and record the question with status `answered` and the answer
  "Decided by the agent (to confirm): <your pick>. Options: <…>. Why: <…>".
- Keep it `open` only when deciding it would change or add to the approved Brief, Change proposal or UX design, or needs money, an
  account, a secret or a platform setting, or a choice only the PM or the tech lead can make. Those stop the run for a
  human, so keep them few and specific."""
HANDS_OFF = """This Brief runs **hands-off** (orchestrator card: Hands-off mode): once its Plan is approved and the human has done
the setup tasks, agents build, review, decide and fix everything without a human until the end. So:
- Architecture: fix the exact name and place of everything a human must create (accounts, records, secrets, parameters) here,
  so that it can exist before any code does. Name what needs prod, a real mailbox, a store console or human eyes.
- Test design: a case that needs a person, prod or a real mailbox is `level: manual`; every other case runs on dev.
- Plan: Plan rule 19. `review: two_ai`, never `human`, on the tasks a human would otherwise review. Settle here what would otherwise become a question during the implementation.
"""
QUESTIONS_SPEC = """Open questions: the Change proposal's gate is the PM's in every mode. Anything you can't trace to the Brief or
an answer goes into Open questions with the options you see and your recommendation, status `open`; the PM answers
them at the gate. Mark every proposal you make `inferred`."""


def read(root, rel):
    p = os.path.join(root, rel)
    if not os.path.isfile(p):
        sys.exit(f'error: {rel} not found')
    return open(p, encoding='utf-8').read()


def meta_of(path):
    text = open(path, encoding='utf-8').read()
    return (front_matter(text) if path.endswith('.md') else (yaml.safe_load(text) or {})), text


BESIDE = """## Built at the same time

Another Brief is built on its own branch while this one is, and both are merged into the main branch when they are done:

{which}

Read its Architecture and Plan as far as they exist. In the Architecture, list under the risks the files that both are expected to
change, and keep that list short: put new code into files of its own, and change a shared file only where you have to. Only one of the two
may add or replace a store (a table, a user pool, a bucket, a key, a secret): both use one dev environment, one after the other, and a
deployment of the one would remove the other's. If both need one, say so in an open question. In the Plan, put the tasks that change the
shared files early.

"""


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('step', choices=list(CARD)); ap.add_argument('brief')
    ap.add_argument('--target', required=True, help='the artifact ID to write, e.g. CP-002')
    ap.add_argument('--part', choices=['cases', 'strategy'])
    ap.add_argument('--parents', nargs='*', default=[], help='parent artifact IDs besides the Brief (approved)')
    ap.add_argument('--context', nargs='*', default=[], help='other artifacts to inline, not parents (any status)')
    ap.add_argument('--autonomous', action='store_true')
    ap.add_argument('--hands-off', action='store_true', help='with --autonomous: the Brief runs hands-off after its Plan')
    ap.add_argument('--beside', action='append', default=[], metavar='BRF-nnn=REF', help='a Brief built at the same time, and its branch')
    ap.add_argument('--findings', help='a gate round asked for changes: its findings (file)')
    ap.add_argument('-o', '--out'); ap.add_argument('--root')
    a = ap.parse_args()
    root = a.root or find_root(os.getcwd())

    brief_path = find_artifact(root, a.brief)
    folder = os.path.relpath(os.path.dirname(brief_path), root)
    bmeta, btext = meta_of(brief_path)
    if bmeta.get('status') != 'approved':
        sys.exit(f'error: {a.brief} is {bmeta.get("status")}, not approved')
    parents = []
    for pid in a.parents:
        p = find_artifact(root, pid)
        m, t = meta_of(p)
        ok = m.get('status') == 'approved' or (pid.startswith('TST-') and a.part == 'strategy' and
                                               ((m.get('approvals') or {}).get('cases') or {}).get('by'))
        if not ok:
            sys.exit(f'error: parent {pid} is {m.get("status")}, not approved')
        parents.append((pid, m.get('version'), os.path.relpath(p, root), t))
    context = []
    for cid in a.context:
        p = find_artifact(root, cid)
        context.append((cid, os.path.relpath(p, root), open(p, encoding='utf-8').read()))

    target_rel = os.path.join(folder, FILES[a.step].split(' ')[0].split(',')[0].format(id=a.target))
    exists = os.path.isfile(os.path.join(root, target_rel))
    related = []
    for rb in bmeta.get('related') or []:
        try:
            rdir = os.path.dirname(find_artifact(root, rb))
        except LookupError:   # retired (L-063): its feature folders say what it delivered
            continue
        for f in sorted(os.listdir(rdir)):
            if f.endswith(('.md', '.yaml')) and not f.endswith('.view.md'):
                related.append(os.path.relpath(os.path.join(rdir, f), root))

    if a.step == 'proposal':
        questions = QUESTIONS_SPEC
    else:
        questions = QUESTIONS_AUTONOMOUS if a.autonomous else QUESTIONS_SUPERVISED
    part = f" — {a.part} part" if a.part else ''
    if a.findings:
        job = (f"A gate round asked for changes to {a.target} (draft){part}. Fix every `blocking` and `major` finding below "
               f"in the same draft and version (no new version, no Changelog row: the artifact isn't approved yet). Answer "
               f"each finding in your hand-over: fixed (where) or why not.\n\n### Findings\n\n" +
               open(a.findings, encoding='utf-8').read().strip())
    elif exists:
        job = (f"Complete {a.target}{part} in `{target_rel}`: it exists as a draft. "
               + ("Fill the strategy part (levels, environments, tooling, `strategy` fields) from the approved Architecture; "
                  "don't change any case's given/when/then, data or `verifies` (the cases part is approved)."
                  if a.part == 'strategy' else "Finish it without changing what is already approved."))
    else:
        job = (f"Draft {a.target}{part}, version 1, status `draft`, as {FILES[a.step].format(id=a.target)} in `{folder}/`, "
               f"from the template. Set `parents` to: {', '.join(f'{p} v{v}' for p, v, _, _ in parents) or a.brief}.")
    beside = '' if not a.beside else BESIDE.format(which='\n'.join(
        f'- {b} on `{ref}`: `git ls-tree -r --name-only {ref} sdlc/artifacts/` lists its artifacts, `git show {ref}:<path>` shows one'
        for b, ref in (x.split('=', 1) for x in a.beside)))
    header = f"""# Step packet — {a.step}{part} for {a.brief}: {a.target}

- step: {a.step}{part}
- brief: {a.brief} v{bmeta.get('version')}
- target: {a.target} ({target_rel})
- parents: {', '.join(f'{p} v{v}' for p, v, _, _ in parents) or '-'}
- mode: {'hands_off' if a.hands_off else 'autonomous' if a.autonomous else 'supervised'}
- pace: {bmeta.get('pace') or 'standard'}

## Your job

{job}

Rules: follow `sdlc/agents/_shared.md` and your role card (`sdlc/agents/{CARD[a.step]}.md`), the template and the
conventions below. Write only inside `{folder}/`. Write plain IDs; links are added by `linkify.py`. Run the step's checker
yourself before you finish (conventions: the checker for this artifact; also `python3 sdlc/tools/checklinks.py` on
Markdown files) and fix what it finds. Commit on this branch with a message starting "{a.target}"; don't push.

{beside}{HANDS_OFF + chr(10) if a.hands_off else ''}{questions}

## Hand-over (end your run with exactly this block)

```
status: done | blocked
files: [<paths you wrote>]
open_questions: [<IDs still open>]
decided: [<IDs you decided, autonomous mode>]
notes: <one or two lines>
```
"""
    parts = [header]
    for title, rel in (('Shared rules', 'sdlc/agents/_shared.md'), (f'Role card: {CARD[a.step]}', f'sdlc/agents/{CARD[a.step]}.md'),
                       (f'Template: {TEMPLATE[a.step]}', f'sdlc/templates/{TEMPLATE[a.step]}'),
                       ('Conventions', 'sdlc/conventions.md')):
        parts.append(f'## {title} (`{rel}`)\n\n' + read(root, rel))
    con = os.path.join(root, 'sdlc', 'constitution.md')
    if os.path.isfile(con):
        parts.append('## Constitution (`sdlc/constitution.md`)\n\n' + open(con, encoding='utf-8').read())
    parts.append(f'## Brief: {a.brief} (`{os.path.relpath(brief_path, root)}`)\n\n' + btext)
    for pid, v, rel, t in parents:
        parts.append(f'## Parent: {pid} v{v} (`{rel}`)\n\n' + t)
    for cid, rel, t in context:
        parts.append(f'## Context: {cid} (`{rel}`)\n\n' + t)
    if exists:
        parts.append(f'## Current draft: {a.target} (`{target_rel}`)\n\n' + open(os.path.join(root, target_rel), encoding='utf-8').read())
    if related:
        parts.append('## Related Briefs\' artifacts (read as needed; the product as it is)\n\n' +
                     '\n'.join(f'- `{r}`' for r in related))
    text = '\n\n'.join(p.rstrip() for p in parts) + '\n'
    h = hashlib.sha256(text.encode('utf-8')).hexdigest()
    if a.out:
        os.makedirs(os.path.dirname(os.path.abspath(a.out)), exist_ok=True)
        open(a.out, 'w', encoding='utf-8').write(text)
    else:
        sys.stdout.write(text)
    print(f'packet_hash {h}', file=sys.stderr if not a.out else sys.stdout)


if __name__ == '__main__':
    main()
