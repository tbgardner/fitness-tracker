"""sdlc/run — the orchestrator's steps as commands (orchestrator card v3). Each command does ONE step, prints
Done / Found / Next / Waiting for, and stops. Nothing starts on its own, and only `auto` goes on when its terminal closes.

  sdlc/run use [PLAN-nnn|default] the Plan every later command of this checkout runs for (kept in .sdlc/plan,
                                  not committed); with no argument, shows which Plan is active and why
  sdlc/run --plan PLAN-nnn CMD …  one command for another Plan. Which Plan: --plan, then SDLC_PLAN (set by
                                  `sdlc/run auto` for its Brief's Plan), then `sdlc/run use`, then run.yaml's `plan`
  sdlc/run status                 ready, open, merged and blocked tasks of the plan; run settings
  sdlc/run task TASK-n            the whole task: start → implement → pr → review → merge → records, with fixes; it
                                  stops for blocking questions (after one round of the agent's own picks), your
                                  review or approval, escalation and repeated failures. Re-run it to continue.
  sdlc/run task TASK-n --answer "Q-TASK-n-1: option a" [--answer ...] [--message FILE]
                                  answers the agent's open questions (the fix step, S4), then goes on as above:
                                  pr → review → merge → records. "Q-…: … given_to: [TASK-m]" gives the work to a later
                                  task, which gets the answer with its packet; no separate change is made then
  sdlc/run task TASK-n --defer Q-TASK-n-1 [--defer "Q-TASK-n-2: option b"]
                                  postpones questions (L-052): the agent goes on with its recommended option (or
                                  yours) as a provisional answer; the task's records add it to the Brief's digest,
                                  which the milestone's sign-off waits for. Not for `changes_artifact` or
                                  `needs_change_in` questions
  sdlc/run wave N|next [--dry-run] every ready agent task of Plan wave N on one start signal: test agents in parallel
                                  (sdlc/run.yaml → parallel), then `sdlc/run task` one task at a time; stops where
                                  `task` stops. Re-run it to continue.
  sdlc/run start TASK-n           S1: branch + worktree from the protected branch, context packet
  sdlc/run implement TASK-n       S2: the coding or test agent, headless, through the agent adapter (usage logged)
  sdlc/run pr TASK-n              S3: local checks, push, change request, pipeline result
  sdlc/run review TASK-n          S5: a fresh review agent (usage logged); posts the round's summary comment
  sdlc/run fix TASK-n             S4: the same coding agent gets the pipeline failure or the review findings
                                  (stops first when an open blocking question needs another component's
                                  change and no finished FLC resolves it; --force sends the agent anyway)
  sdlc/run fix TASK-n --answer "Q-TASK-n-1: option a" [--answer ...] [--revise]
                                  S4: answers to the agent's open questions, typed inline (repeat --answer, one
                                  per question; with --message FILE too, the file follows the answers). An answer
                                  to a question with `changes_artifact: [ARCH-nnn|TST-nnn|PLAN-nnn]` (or any answer,
                                  with --revise) also queues a revision: `sdlc/run revise TASK-n` drafts it
  sdlc/run revise TASK-n [--dry-run]
                                  the owning agents draft the new versions an answer needs, in order on one branch:
                                  Architecture (architecture agent: only the sections the answer needs), Test design (test-design
                                  agent: strategy and levels only), then the Plan (planning agent; it always moves to
                                  the new parents). One "Revise ARCH-nnn to vN and PLAN-nnn to vM" change request; the
                                  task waits for it (merge refuses). Change proposal and Brief changes stay with the PM's step
  sdlc/run revise TASK-n --approve [--as NAME]
                                  you reviewed the revision: confirms each artifact's approval checklist in that
                                  order, adds the approvals to the same change request, merges it, pulls; then
                                  `sdlc/run task TASK-n` goes on
  sdlc/run flc TASK-n [--dry-run]  the fast-lane agent drafts the fast-lane change an answer needs (a blocking
                                  question with `needs_change_in: [COMP-n]`): the FLC record and its change, as one
                                  "FLC-nnn/TASK-1: …" change request; the task waits until the record is done
  sdlc/run flc TASK-n --answer "Q-FLC-nnn-1: option a" [--answer ...]
                                  answers to the fast-lane agent's own questions (it stopped with "needs a
                                  decision first"): recorded on the pending change, sent with the next draft, and
                                  passed to the task's agent when the record is done
  sdlc/run flc FLC-nnn [--message FILE] [--dry-run]
                                  the task of an approved fast-lane record written by hand: the coding or test agent
                                  makes its change on branch flc/FLC-nnn and a "FLC-nnn/TASK-1: …" change request opens;
                                  run again to send the pipeline failure (or --message FILE, your review) to the same agent
  sdlc/run flc FLC-nnn --approve  merges it once the pipeline passes, after your review; then `sdlc/run done FLC-nnn`
  sdlc/run flc TASK-n --approve [--as NAME]
                                  you reviewed it: records your approval in the record, merges it once its pipeline
                                  passes, then runs `sdlc/run done FLC-nnn`
  sdlc/run merge TASK-n [--approve] [--minutes M]
                                  S6: merges if the merge rules allow (--approve = you reviewed and approve it)
  sdlc/run records TASK-n         S7: commits the closed review rounds and the usage entries to the protected branch
  sdlc/run close TASK-n --evidence RUN [--evidence RUN ...] [--approve] [--as NAME] [--minutes M]
                                  S6+S7 for a task that needs no code change (hand-over `no_change`, no commits):
                                  checks that the task's cases pass in those pipeline runs of the protected branch
                                  (RUN = run link or id, e.g. the post-deployment and nightly runs); with --approve,
                                  merges a "PLAN-nnn/TASK-n: … (no code change)" change request that holds the close
                                  record (sdlc/reviews/…/no-change.yaml) and the usage entries
  sdlc/run confirm TASK-n [--finding TEXT ...] [--as NAME] [--minutes M]
                                  S6+S7 for a human task: you confirm each item of its definition of done; merges a
                                  "PLAN-nnn/TASK-n: …" change request that holds the confirm record
                                  (sdlc/reviews/…/human.yaml, with your findings) and the usage entries, so the task
                                  counts as merged and the tasks that depend on it can start
  sdlc/run accept MS-n [--evidence RUN ...]
                                  step 7: the milestone's acceptance report, from its cases' results in finished
                                  pipeline runs of the protected branch (default: the newest of each workflow in
                                  run.yaml → acceptance.workflows)
  sdlc/run accept MS-n --signoff [--decision accepted|rejected] [--clients LIST] [--notes TEXT] [--as NAME] [--minutes M]
                                  the PM's decision, after the demo; merges the report
  sdlc/run consolidate CP-nnn [--dry-run] | --approve [--as NAME] [--yes]
                                  step 7a, once every milestone of the Change proposal's Plan is accepted: the proposal
                                  agent consolidates its items into the feature folders its `features` names; opens
                                  "Consolidate CP-nnn into …" and waits for the PM; --approve merges it
  sdlc/run retire [BRF-nnn ...] [--dry-run]
                                  automatic, no human gate (L-063): deletes what the feature folders own and nothing
                                  reads any more (a Brief once consolidated, released and its feedback reports written;
                                  a done fast-lane record once the folders own its items), keeps what the tools still
                                  need in sdlc/features/register.yaml, opens "Retire …" and merges it; `sdlc/run auto`
                                  runs it too
  sdlc/run release                step 8, its own step (L-060): accepted milestones not released yet, the open release
  sdlc/run release --version X.Y.Z [--targets android,ios] [--milestones PLAN-nnn/MS-n,…] [--dry-run]
                                  when you decide to ship: a release record REL-nnn for every accepted milestone not
                                  released yet (of any Plans and Briefs); the release agent writes rollout, rollback
                                  and release notes; opens "Release REL-nnn (X.Y.Z)". Deploys and submits nothing
  sdlc/run release REL-nnn --approve [--accept-issues] [--as NAME] [--yes]
                                  the PM and tech lead approve it (Release rule 1 checked) and merge it
  sdlc/run release REL-nnn --mark in_progress|released|rolled_back [--smoke RUN] [--notes TEXT] [--as NAME]
                                  after you did its rollout.steps: records how it went
  sdlc/run ship [--title TEXT] [--no-merge] [--keep-branch] [--force]
                                  for changes made by hand: pushes this branch, opens its change request, waits for the
                                  pipeline, merges and pulls
  sdlc/run adopt TASK-n --round N take over a change request opened before sdlc/run (N = review rounds done)
  sdlc/run answer ARTIFACT-ID --answer "Q-1: …" [--answer …] | --accept-recommendations [--except Q-n,…] [--as NAME]
                                  your answers to a draft artifact's open questions (Brief, Change proposal, Architecture, Test design,
                                  Plan, UX design, CON): its authoring agent applies them, the checks run, it is merged
                                  again as a draft; then its gate
  sdlc/run approve ARTIFACT-ID [--as NAME] [--part cases|strategy]
                                  the human approves a draft artifact: checks, checklist, approval change request
  sdlc/run done FLC-nnn [--cr N]  marks an approved fast-lane record done once its code is merged: confirm its
                                  definition of done; tasks waiting on its `resolves_questions` can then go on
  sdlc/run cleanup [--dry-run]    after a Plan's tasks: commits the records merged tasks still owe, then removes the
                                  worktrees and local branches of its merged and dropped tasks. What holds work that
                                  is nowhere else stays, and is named. The end of `auto` and `signoff` run it
  sdlc/run rerun TASK-n | N       re-run the failed or cancelled pipeline jobs of a task's (or #N's) change request

Autonomous run mode (run.yaml → autonomy; orchestrator card: Autonomous mode; sdlc/design/autonomy.md):
  sdlc/run auto BRF-nnn [--dry-run]
                                  one Brief from its approved version to accepted milestones: drafts, AI gates, waves,
                                  acceptance reports; stops only at the Change proposal, UX design and milestone sign-off gates and
                                  the hard stops. Run it again to continue
  sdlc/run draft proposal|architecture|test-design|plan BRF-nnn [--part cases|strategy] [--findings FILE] [--dry-run]
                                  steps 2–4: the step's agent drafts the Brief's next artifact (packet: step_context.py);
                                  its checker and the validators run; it is merged as `status: draft`
  sdlc/run approve ARTIFACT-ID --agent [--part cases|strategy]
                                  the AI gate: the gate-review agent approves an Architecture, Test design, Plan or fast-lane
                                  record in the human's place (also `revise TASK-n --approve --agent`, `flc TASK-n
                                  --approve --agent`, `done FLC-nnn --agent`); its record goes to sdlc/reviews/gates/
  sdlc/run digest BRF-nnn [--confirm D-1,D-2|all] [--overturn D-n --message FILE]
                                  what agents decided and AI gates approved (sdlc/autonomy/BRF-nnn.yaml), for you
  sdlc/run digest BRF-nnn --review the same in the terminal: the entries with a risk one by one, the others together

Hands-off run mode (autonomy.mode hands_off; orchestrator card: Hands-off mode). `sdlc/run auto` as above, but once your setup
tasks are done no task waits for you: what the agents can't settle is set aside, and everything comes to you once, at the end:
  sdlc/run aside TASK-n [--answer TEXT ...|--message FILE|--retry|--mine|--drop]
                                  a task the run set aside: why, and your decision
  sdlc/run pace BRF-nnn [fast|standard]
                                  your choice per Brief, asked before it is approved (Brief rule 9); without one, what both mean
  sdlc/run golive BRF-nnn         a Brief whose tests all passed goes to production by itself (autonomy.auto_release); `auto` runs it
  sdlc/run signoff BRF-nnn --clients LIST [--notes TEXT]
                                  after the digest and the demo: the final human tasks, then one sign-off for all milestones
  `auto` and `task` run these themselves:
  sdlc/run decide TASK-n          a separate agent settles the questions the task waits on
  sdlc/run redraft TASK-n flc|revise
                                  fixes a drafted fast-lane change or revision that its gate or pipeline refused
  sdlc/run watch TASK-n           the protected branch after the task's merge: one re-run, one fix, else the revert;
                                  autonomy.watch_later names workflows it leaves for the next task's watch
                                  (`pr` also runs the review while the pipeline runs: autonomy.review_during_pipeline)
  sdlc/run devtest MS-n           the milestone's tests on dev (autonomy.dev_tests), with at most two rounds of fixes; the project's
                                  local tests come first (autonomy.local_tests) and hold them back while a case fails
                                  (MS-1,MS-2: one round for several milestones; autonomy.dev_tests_at: end)
  sdlc/run rework BRF-nnn         agents change what you overturned in the digest
Parallel Briefs (run.yaml → parallel_briefs; orchestrator card: Parallel Briefs; hands-off mode only). Each Brief is built on its
branch epic/BRF-nnn in a folder of its own; the protected branch holds only finished Briefs:
  sdlc/run parallel               the parallel Briefs: how far each is from the protected branch, and which files would conflict
  sdlc/run parallel start BRF-nnn from the main folder: the branch, and a clone next to this one (<this folder>-brf-nnn); from then
                                  on every command for the Brief runs there; it prints the line that starts the run
  sdlc/run parallel land          in the Brief's folder, once `auto` says so: merges it with a merge commit; then `auto` again there
  sdlc/run parallel sync          brings the protected branch into the Brief's; `auto` runs it when it is due
`approve`, `done`, `records`, `close`, `confirm`, `draft`, `answer` and `digest` resume: run again after a failed pipeline and they wait for and merge the open change request.

Settings: sdlc/run.yaml. Local state (gitignored): .sdlc/tasks/, .sdlc/packets/, .sdlc/worktrees/, .sdlc/locks/.
Renumbered plans (Plan rule 13): merged titles map to current numbers by commit ancestry, open change requests by
title text. Local state keeps the number it was started with: finish started tasks before a renumbered plan merges.
Exit code 1 when the step failed or isn't allowed now, 3 when it broke; in the hands-off mode, 4 when the task is set aside
and 5 when the whole run has to stop."""
# This file is the entry point (sdlc/run) and the command line; the commands live in run_*.py next to it. Each module
# imports only from the modules above it in this list:
#   run_core       settings, the active Plan, and the helpers every command shares
#   run_worktrees  where tasks work, what they leave behind, and cleanup
#   run_gates      approve, answer and draft (the artifact gates, and the AI gate)
#   question_text  open questions and answers, read from free text
#   run_revise     revise
#   run_questions  what a task waits on: open questions, awaited artifact versions, outside blockers
#   run_flc        flc and done (fast-lane changes)
#   run_steps      status and the task steps S1–S7: start, implement, pr, adopt, review, fix, merge, records; rerun
#   run_task       task (the steps in order)
#   run_finish     ship, accept, consolidate, retire, release, close and confirm
#   run_parallel   parallel: Briefs built at the same time, each on its own branch and in its own folder
#   run_handsoff   the hands-off run mode: decide, redraft, watch, devtest, aside, rework, golive and signoff
#   run_auto       use, wave, auto and digest
import argparse, os, re, sys, traceback
from run_core import BASE, BROKE, PLAN_ID, report
from sdlc_lib import PACES
from run_worktrees import cmd_cleanup
from run_gates import STEP_KIND, cmd_answer, cmd_approve, cmd_draft, cmd_pace
from run_revise import cmd_revise
from run_flc import cmd_done, cmd_flc
from run_parallel import cmd_parallel
from run_steps import (cmd_adopt, cmd_fix, cmd_implement, cmd_merge, cmd_pr, cmd_records, cmd_rerun, cmd_review,
                       cmd_start, cmd_status)
from run_task import cmd_task
from run_finish import cmd_accept, cmd_close, cmd_confirm, cmd_consolidate, cmd_release, cmd_retire, cmd_ship
from run_handsoff import cmd_aside, cmd_decide, cmd_devtest, cmd_golive, cmd_redraft, cmd_rework, cmd_signoff, cmd_watch
from run_auto import cmd_auto, cmd_digest, cmd_use, cmd_wave


def main():
    ap = argparse.ArgumentParser(prog='sdlc/run', description=__doc__.split('\n\n')[0], formatter_class=argparse.RawDescriptionHelpFormatter, epilog=__doc__.split('\n\n', 1)[1])
    sub = ap.add_subparsers(dest='cmd', required=True)
    sub.add_parser('status').set_defaults(fn=cmd_status)
    p = sub.add_parser('use', help='the Plan every later command of this checkout runs for (.sdlc/plan); no argument: '
                                   'show the active Plan')
    p.add_argument('plan', nargs='?', help="PLAN-nnn, a Plan file's path, or `default` (run.yaml's plan)")
    p.set_defaults(fn=cmd_use)
    for name, fn in (('start', cmd_start), ('implement', cmd_implement), ('pr', cmd_pr), ('review', cmd_review),
                     ('fix', cmd_fix), ('adopt', cmd_adopt), ('merge', cmd_merge), ('records', cmd_records)):
        p = sub.add_parser(name)
        p.add_argument('task')
        if name == 'adopt':
            p.add_argument('--round', type=int, default=0, help='review rounds already done on this change request')
        if name == 'fix':
            p.add_argument('--message', help='send this file to the agent instead of the failure or the findings '
                                             '(used by `sdlc/run task` for open questions). It is also posted as a comment '
                                             'on the change request (public repository: no secrets or emails)')
            p.add_argument('--answer', action='append', metavar='TEXT',
                           help='an answer to one of the agent\'s open questions, e.g. "Q-TASK-18-1: option a"; repeat for '
                                'each question. Sent like --message (and posted on the change request unless --no-post)')
            p.add_argument('--no-post', action='store_true', help='send --message or --answer to the agent without posting it')
            p.add_argument('--defer', action='append', metavar='Q[: ANSWER]',
                           help='postpone a question (L-052): "Q-TASK-18-1" takes the agent\'s recommended option, "Q-TASK-18-1: option b" '
                                '"yours; either way provisional: the task goes on and the question becomes a digest entry to '
                                'confirm or overturn before the milestone is accepted. Refused for a question that changes an '
                                'approved artifact or needs another component\'s change. Repeat for each question')
            p.add_argument('--force', action='store_true', help='run the agent even when an open blocking question needs '
                                                                'another component\'s change (see FLC)')
            p.add_argument('--revise', action='store_true', help='these answers need new artifact versions (a Plan version by default), also for questions '
                                                                 'without `changes_artifact` (then `sdlc/run revise`)')
            p.add_argument('--no-revise', action='store_true', help='these answers need no new artifact version, even for a '
                                                                    'question marked `changes_artifact` (L-041)')
        if name == 'merge':
            p.add_argument('--approve', action='store_true', help='you reviewed the change request and approve the merge')
            p.add_argument('--minutes', type=int, help='minutes you spent reviewing (logged as human usage)')
        p.set_defaults(fn=fn)
    p = sub.add_parser('task', help='run one task end to end: implement, pr, review, merge, records (with fixes)')
    p.add_argument('task')
    p.add_argument('--answer', action='append', metavar='TEXT',
                   help='an answer to one of the agent\'s open questions, e.g. "Q-TASK-18-1: option a"; repeat for each '
                        'question. Sent with `sdlc/run fix` first (posted on the change request unless --no-post), '
                        'then the task goes on')
    p.add_argument('--message', help='a file sent to the agent with the answers (like `sdlc/run fix --message`)')
    p.add_argument('--no-post', action='store_true', help='send --answer or --message without posting it')
    p.add_argument('--defer', action='append', metavar='Q[: ANSWER]',
                   help='postpone a question (L-052): "Q-TASK-18-1" takes the agent\'s recommended option, "Q-TASK-18-1: option b" '
                '"yours; either way provisional: the task goes on and the question becomes a digest entry to '
                'confirm or overturn before the milestone is accepted. Refused for a question that changes an '
                'approved artifact or needs another component\'s change. Repeat for each question')
    p.add_argument('--force', action='store_true', help='with --answer: run the agent even when an open blocking question '
                                                        'needs another component\'s change')
    p.add_argument('--revise', action='store_true', help='with --answer: the answers need new artifact versions (drafted by '
                                                         '`sdlc/run revise`), also for questions without `changes_artifact`')
    p.add_argument('--no-revise', action='store_true', help='with --answer: no new artifact version, even for a question '
                                                            'marked `changes_artifact`')
    p.set_defaults(fn=cmd_task)
    p = sub.add_parser('revise', help='draft the Architecture, Test-design and Plan versions an answer needs (their owning agents), or approve and merge them')
    p.add_argument('task')
    p.add_argument('--approve', action='store_true', help='you reviewed the drafted revision: approve it and merge it')
    p.add_argument('--as', dest='as_', help='with --approve: approver name and role; default: git user.name')
    p.add_argument('--agent', action='store_true', help='with --approve: the AI gate approves (autonomous run mode)')
    p.add_argument('--dry-run', action='store_true', help='print the first owning agent\'s packet; run nothing')
    p.set_defaults(fn=cmd_revise)
    p = sub.add_parser('flc', help='TASK-n: draft the fast-lane change an answer needs; FLC-nnn: run an approved record\'s task')
    p.add_argument('task')
    p.add_argument('--approve', action='store_true', help='you reviewed the drafted change: approve it, merge it, mark it done')
    p.add_argument('--as', dest='as_', help='with --approve: approver name; default: git user.name')
    p.add_argument('--dry-run', action='store_true', help='print the fast-lane agent\'s packet; run nothing')
    p.add_argument('--answer', action='append', metavar='TEXT',
                   help='an answer to one of the fast-lane agent\'s own questions, e.g. "Q-FLC-013-1: A"; repeat for each')
    p.add_argument('--message', help='with FLC-nnn: a file sent to the agent (your review), with a new push and pipeline')
    p.add_argument('--minutes', type=int, help='with FLC-nnn --approve: minutes you spent reviewing (human usage)')
    p.add_argument('--agent', action='store_true', help='with TASK-n --approve: the AI gate approves (autonomous run mode)')
    p.set_defaults(fn=cmd_flc)
    p = sub.add_parser('wave', help='every ready agent task of a Plan wave: test agents in parallel, then one task at a time')
    p.add_argument('wave', help='wave number (Wave column of the Plan view), or `next`')
    p.add_argument('--tasks', help='comma-separated task ids: only these tasks of the wave')
    p.add_argument('--dry-run', action='store_true', help='show what would run; start nothing')
    p.add_argument('--no-parallel', action='store_true', help='no parallel agent runs')
    p.set_defaults(fn=cmd_wave)
    p = sub.add_parser('accept', help='step 7: build a milestone\'s acceptance report; --signoff records the PM\'s decision')
    p.add_argument('milestone', help='MS-n of the Plan in run.yaml')
    p.add_argument('--evidence', action='append', metavar='RUN', help='a finished pipeline run of the protected branch '
                   '(link or id); repeat. Default: the newest of each workflow in run.yaml acceptance.workflows')
    p.add_argument('--signoff', action='store_true', help='record the PM\'s decision and merge the report')
    p.add_argument('--yes', action='store_true', help='with --signoff: asked already (`sdlc/run signoff`, hands-off run mode)')
    p.add_argument('--decision', choices=['accepted', 'rejected'], default='accepted')
    p.add_argument('--clients', help='with --signoff: where you tried the demo, e.g. web,android,ios')
    p.add_argument('--notes', help='with --signoff: what you tried; reactions to inferred ACs')
    p.add_argument('--as', dest='as_', help='with --signoff: your name and role; default: git user.name')
    p.add_argument('--minutes', type=int, help='with --signoff: minutes you spent (logged as human usage)')
    p.set_defaults(fn=cmd_accept)
    p = sub.add_parser('consolidate', help='step 7a: the proposal agent consolidates an accepted Change proposal into the '
                                           'feature folders its `features` names; --approve: the PM approves and merges it')
    p.add_argument('proposal', help='CP-nnn, every milestone of its Plan accepted')
    p.add_argument('--approve', action='store_true', help='approve and merge the open consolidation change request')
    p.add_argument('--as', dest='as_', help='with --approve: your name and role; default: git user.name')
    p.add_argument('--yes', action='store_true', help='with --approve: skip the confirmation question')
    p.add_argument('--dry-run', action='store_true', help='write the packet and stop')
    p.set_defaults(fn=cmd_consolidate)
    p = sub.add_parser('retire', help='delete what the feature folders own and nothing reads any more, keep what the '
                                      'tools need in the register, and merge it (automatic; L-063)')
    p.add_argument('briefs', nargs='*', help='BRF-nnn (default: every Brief and fast-lane record that can go)')
    p.add_argument('--dry-run', action='store_true', help='check only')
    p.set_defaults(fn=cmd_retire)
    p = sub.add_parser('release', help='step 8, when you decide to ship: what waits for a release; --version drafts a '
                                       'release record; REL-nnn --approve or --mark records the gate and the outcome')
    p.add_argument('release', nargs='?', help='REL-nnn, with --approve or --mark')
    p.add_argument('--version', help='draft a release with this version, e.g. 1.0.0')
    p.add_argument('--targets', help='with --version: what it ships, of web,backend,android,ios (default: android,ios)')
    p.add_argument('--milestones', help='with --version: only these accepted milestones, e.g. PLAN-001/MS-1,PLAN-002/MS-1 '
                                        '(default: every accepted milestone not released yet)')
    p.add_argument('--approve', action='store_true', help='approve the open release change request and merge it')
    p.add_argument('--accept-issues', action='store_true', help='with --approve: you accept shipping its open issues')
    p.add_argument('--mark', choices=['in_progress', 'released', 'rolled_back'], help='record how the rollout went')
    p.add_argument('--smoke', metavar='RUN', help='with --mark: the production smoke-test run that passed')
    p.add_argument('--notes', help='with --mark: what happened')
    p.add_argument('--as', dest='as_', help='your name and role; default: git user.name')
    p.add_argument('--yes', action='store_true', help='with --approve: skip the confirmation question')
    p.add_argument('--dry-run', action='store_true', help='with --version: say what it would ship; change nothing')
    p.set_defaults(fn=cmd_release)
    p = sub.add_parser('ship', help='push this branch, open its change request, wait for the pipeline, merge, then pull '
                                    f'{BASE}: for changes made by hand')
    p.add_argument('--title', help="the change request's title (default: the commit's subject, or the branch name)")
    p.add_argument('--no-merge', action='store_true', help='stop once the pipeline has passed, for a review first')
    p.add_argument('--keep-branch', action='store_true', help='keep the local branch after the merge')
    p.add_argument('--force', action='store_true', help='also ship a branch an sdlc/run command made (no bookkeeping)')
    p.set_defaults(fn=cmd_ship)
    p = sub.add_parser('close', help='close a task that needs no code change, from pipeline runs where its cases pass')
    p.add_argument('task')
    p.add_argument('--evidence', action='append', metavar='RUN', help='a pipeline run of the protected branch (link or '
                                                                       'id) whose test results prove the cases; repeat')
    p.add_argument('--approve', action='store_true', help='you checked the runs: merge the close record')
    p.add_argument('--as', dest='as_', help='with --approve: your name; default: git user.name')
    p.add_argument('--minutes', type=int, help='with --approve: minutes you spent (logged as human usage)')
    p.add_argument('--agent', action='store_true', help='hands-off run mode: the tests on dev (autonomy.dev_tests) are the proof')
    p.set_defaults(fn=cmd_close)
    p = sub.add_parser('rerun', help='re-run failed or cancelled pipeline jobs (runner problems)')
    p.add_argument('target', help='TASK-n, or a change request number')
    p.set_defaults(fn=cmd_rerun)
    p = sub.add_parser('approve', help='approve a draft artifact (the human gate)')
    p.add_argument('artifact', help='artifact id, e.g. CP-001, BRF-003, or CON for the constitution')
    p.add_argument('--as', dest='as_', help='approver name and role, e.g. "Tiberiu (PM)"; default: git user.name')
    p.add_argument('--part', choices=['cases', 'strategy'], help='for a test design: approve only this part')
    p.add_argument('--agent', action='store_true', help='the AI gate (autonomous run mode): the gate-review agent approves '
                                                        'an Architecture, Test design, Plan or fast-lane record in your place')
    p.set_defaults(fn=cmd_approve)
    p = sub.add_parser('auto', help='autonomous run mode: one Brief from approved to accepted milestones, until a human gate or a hard stop')
    p.add_argument('brief', help='BRF-nnn, listed in sdlc/run.yaml → autonomy.briefs')
    p.add_argument('--dry-run', action='store_true', help='say what it would do next, and do nothing')
    p.set_defaults(fn=cmd_auto)
    p = sub.add_parser('parallel', help='several Briefs at once, each on its own branch and in its own folder; no argument: an overview')
    p.add_argument('what', nargs='?', choices=['start', 'sync', 'land'])
    p.add_argument('brief', nargs='?', help='BRF-nnn, listed in sdlc/run.yaml → parallel_briefs')
    p.add_argument('--by-agent', action='store_true', help=argparse.SUPPRESS)   # land: autonomy.auto_release
    p.set_defaults(fn=cmd_parallel)
    p = sub.add_parser('draft', help='steps 2–4: the step\'s agent drafts the Brief\'s next artifact; checks; merged as a draft')
    p.add_argument('step', choices=list(STEP_KIND))
    p.add_argument('brief')
    p.add_argument('--part', choices=['cases', 'strategy'], help='test-design: which part (default: the one not approved)')
    p.add_argument('--findings', help='a gate record or findings file: the agent fixes them in the same draft')
    p.add_argument('--dry-run', action='store_true', help='build the packet only')
    p.set_defaults(fn=cmd_draft)
    p = sub.add_parser('answer', help='your answers to a draft artifact\'s open questions: its author applies them; checks; merged')
    p.add_argument('artifact', help='BRF-nnn, CP-nnn, ARCH-nnn, TST-nnn, PLAN-nnn, UXD-nnn or CON (a draft)')
    p.add_argument('--answer', action='append', metavar='TEXT', help='"Q-n: your answer"; repeat for each question')
    p.add_argument('--accept-recommendations', action='store_true',
                   help='answer every other open question with the option it recommends')
    p.add_argument('--except', dest='except_', metavar='Q-n,…', help='with --accept-recommendations: leave these open')
    p.add_argument('--as', dest='as_', help='your name and role, e.g. "Tiberiu (PM)"; default: git user.name')
    p.add_argument('--dry-run', action='store_true', help='print the agent\'s packet; run nothing')
    p.set_defaults(fn=cmd_answer)
    p = sub.add_parser('digest', help='what agents decided and AI gates approved in an autonomous run, for you to confirm')
    p.add_argument('brief')
    p.add_argument('--confirm', help='D-1,D-2 or all')
    p.add_argument('--overturn', metavar='D-n', help='one entry you disagree with (with --message)')
    p.add_argument('--message', help='with --overturn: a file with your answer')
    p.add_argument('--review', action='store_true', help='go through the entries here: those with a risk one by one, the others together')
    p.add_argument('--flush', action='store_true', help='write what the hands-off run decided since its last change request')
    p.add_argument('--reworked', action='append', metavar='D-n=FLC-nnn', help='you changed an overturned decision yourself, with this record')
    p.set_defaults(fn=cmd_digest)
    for name, fn, about in (('decide', cmd_decide, 'the deciding agent settles the questions a task waits on'),
                            ('watch', cmd_watch, 'after a merge: the protected branch\'s runs, one fix, else the revert')):
        p = sub.add_parser(name, help=f'hands-off run mode: {about}')
        p.add_argument('task')
        p.set_defaults(fn=fn)
    p = sub.add_parser('redraft', help='hands-off run mode: fix a drafted fast-lane change or revision that was not approved')
    p.add_argument('task')
    p.add_argument('what', choices=['flc', 'revise'])
    p.set_defaults(fn=cmd_redraft)
    p = sub.add_parser('devtest', help='hands-off run mode: a milestone\'s tests on dev, with fixes')
    p.add_argument('milestone')
    p.add_argument('--skip-local', action='store_true', help='without the local tests before them (autonomy.local_tests)')
    p.set_defaults(fn=cmd_devtest)
    p = sub.add_parser('rework', help='hands-off run mode: agents change what you overturned in the digest')
    p.add_argument('brief')
    p.set_defaults(fn=cmd_rework)
    p = sub.add_parser('aside', help='hands-off run mode: a task the run set aside: why, and your decision')
    p.add_argument('task')
    p.add_argument('--answer', action='append', metavar='TEXT', help='your answer, e.g. "Q-TASK-18-1: option a"; the task goes on with it')
    p.add_argument('--message', help='a file for the task\'s agent; the task goes on with it')
    p.add_argument('--retry', action='store_true', help='start it anew with fresh agents')
    p.add_argument('--by-agent', action='store_true', help=argparse.SUPPRESS)   # with --retry: the run's own second try
    p.add_argument('--mine', action='store_true', help='you do it yourself')
    p.add_argument('--drop', action='store_true', help='leave it, and what depends on it, out of this Brief')
    p.set_defaults(fn=cmd_aside)
    p = sub.add_parser('pace', help='hands-off run mode: how a Brief is built, fast or standard; the PM chooses')
    p.add_argument('brief')
    p.add_argument('pace', nargs='?', choices=PACES)
    p.set_defaults(fn=cmd_pace)
    p = sub.add_parser('golive', help='hands-off run mode: a Brief whose tests all passed goes to production (autonomy.auto_release)')
    p.add_argument('brief')
    p.set_defaults(fn=cmd_golive)
    p = sub.add_parser('signoff', help='hands-off run mode: the final human tasks and one sign-off for the whole Brief')
    p.add_argument('brief')
    p.add_argument('--clients', help='where you tried the demo, e.g. web,android,ios')
    p.add_argument('--notes', help='what you tried')
    p.set_defaults(fn=cmd_signoff)
    p = sub.add_parser('cleanup', help='after a Plan: commit missing records, remove the worktrees and branches of its finished tasks')
    p.add_argument('--dry-run', action='store_true', help='only say what it would do')
    p.set_defaults(fn=cmd_cleanup)
    p = sub.add_parser('confirm', help='confirm a human task done: its definition of done, findings, a merged record')
    p.add_argument('task')
    p.add_argument('--finding', action='append', metavar='TEXT',
                   help='a finding and what happened to it, e.g. "FLC-018: VoiceOver skips the set list"; repeat')
    p.add_argument('--as', dest='as_', help='your name; default: git user.name')
    p.add_argument('--minutes', type=int, help='minutes you spent on the task (logged as human usage)')
    p.set_defaults(fn=cmd_confirm)
    p = sub.add_parser('done', help='mark an approved fast-lane record done once its code is merged')
    p.add_argument('artifact', help='fast-lane record id, e.g. FLC-006')
    p.add_argument('--cr', help='the merged change request that holds its code (default: titles "FLC-nnn/TASK-1: …")')
    p.add_argument('--agent', action='store_true', help='autonomous run mode: no human confirms the definition of done; '
                                                        'the digest lists it')
    p.set_defaults(fn=cmd_done)
    a = ap.parse_args()
    # Each line at once, also into a pipe: `auto`, `wave` and `task` read each other's output through one, and Python
    # would hold it back until a block is full or the step ends (L-078).
    sys.stdout.reconfigure(line_buffering=True)
    task = getattr(a, 'task', None) or getattr(a, 'target', None)
    if re.fullmatch(r'TASK-\d+', str(task)):   # whose time this command's agents and waits are, and of those it starts (L-094)
        os.environ['SDLC_TASK'] = f'{PLAN_ID}/{task}'
    try:
        a.fn(a)
    except SystemExit as e:
        if not isinstance(e.code, str):   # report()'s exit code
            raise
        print(e.code, file=sys.stderr)    # sh() and the lookups: "error: …"
        sys.exit(BROKE)
    except Exception as e:                # a bug, or a service that didn't answer: say what broke, like any other stop
        traceback.print_exc()
        sys.stderr.flush()
        try:
            report(f'nothing more: `sdlc/run {" ".join(sys.argv[1:])}` broke: {type(e).__name__}: {str(e)[:500]}',
                   found=['the trace above says where; what the command had saved before it is kept'],
                   nxt='the same command again; if it breaks at the same place, it is a bug of the framework: report it',
                   waiting='your decision', ok=False)
        except SystemExit:
            sys.exit(BROKE)


if __name__ == '__main__':
    main()
