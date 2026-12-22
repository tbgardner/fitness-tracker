import * as fs from 'fs';
import * as path from 'path';
import { parse } from 'yaml';
import { readRepoFile } from './repo';

// A reader of .github/workflows/deploy.yml: the jobs, what each needs and its condition, and the manual inputs (TC-6.3.x).
// It reads structure only; a test decides whether the structure is right. Fixtures are small workflow texts (see
// `workflowFixture`) so the reader and the tests built on it can be proven on both a good and a bad workflow.

export interface Job {
  name: string;
  /** `needs`, always a list. */
  needs: string[];
  /** The `if` expression with white space collapsed, or undefined. */
  condition: string | undefined;
  environment: string | undefined;
}

export interface Workflow {
  jobs: Record<string, Job>;
  /** Job names in the order the file declares them. */
  jobOrder: string[];
  /** The `workflow_dispatch` inputs: name to `{ default, type }`. */
  dispatchInputs: Record<string, { default: unknown; type: string | undefined }>;
}

export function parseWorkflow(source: string): Workflow {
  const doc = parse(source) as any;
  const jobs: Record<string, Job> = {};
  for (const [name, job] of Object.entries<any>(doc?.jobs ?? {})) {
    const needs = job.needs === undefined ? [] : Array.isArray(job.needs) ? job.needs : [job.needs];
    const env = typeof job.environment === 'string' ? job.environment : job.environment?.name;
    jobs[name] = {
      name,
      needs: needs.map(String),
      condition: job.if === undefined ? undefined : String(job.if).replace(/\s+/g, ' ').trim(),
      environment: env,
    };
  }
  // YAML 1.1 parsers read the key `on` as true; `yaml` 2 reads it as the string "on".
  const on = doc?.on ?? doc?.[true as any];
  const inputs: Workflow['dispatchInputs'] = {};
  for (const [name, input] of Object.entries<any>(on?.workflow_dispatch?.inputs ?? {})) {
    inputs[name] = { default: input?.default, type: input?.type };
  }
  return { jobs, jobOrder: Object.keys(jobs), dispatchInputs: inputs };
}

/** The repository's deploy workflow. */
export function deployWorkflow(): Workflow {
  return parseWorkflow(readRepoFile('.github', 'workflows', 'deploy.yml'));
}

/** Every job the job needs, directly or not, nearest first. Throws on a `needs` naming a job that doesn't exist. */
export function allNeeds(workflow: Workflow, job: string): string[] {
  const seen: string[] = [];
  const queue = [...jobOf(workflow, job).needs];
  while (queue.length) {
    const next = queue.shift()!;
    if (seen.includes(next)) continue;
    seen.push(next);
    queue.push(...jobOf(workflow, next).needs);
  }
  return seen;
}

function jobOf(workflow: Workflow, name: string): Job {
  const job = workflow.jobs[name];
  if (!job) throw new Error(`No job ${name}; the workflow has: ${workflow.jobOrder.join(', ')}`);
  return job;
}

/** True when the job's condition text contains every one of the fragments (white space ignored). */
export function conditionMentions(workflow: Workflow, job: string, ...fragments: string[]): boolean {
  const condition = (jobOf(workflow, job).condition ?? '').replace(/\s+/g, '');
  return fragments.every((f) => condition.includes(f.replace(/\s+/g, '')));
}

export type FixtureName = 'gated' | 'ungated';

const FIXTURES: Record<FixtureName, string> = {
  // The shape TC-6.3.x wants: prod needs the dev acceptance job and its success; the override only through the manual input.
  gated: `
name: fixture
on:
  workflow_dispatch:
    inputs:
      deploy_prod: { type: boolean, default: true }
      override_reason: { type: string, default: '' }
jobs:
  deploy-dev:
    runs-on: ubuntu-latest
    steps: [{ run: echo dev }]
  acceptance-dev:
    needs: deploy-dev
    runs-on: ubuntu-latest
    steps: [{ run: echo test }]
  deploy-prod:
    needs: [deploy-dev, acceptance-dev]
    if: >-
      !cancelled() && (needs.acceptance-dev.result == 'success'
      || (github.event_name == 'workflow_dispatch' && inputs.override_reason != ''))
    environment: prod
    runs-on: ubuntu-latest
    steps: [{ run: echo prod }]
`,
  // Prod without the acceptance job and without a condition.
  ungated: `
name: fixture
on: push
jobs:
  deploy-dev:
    runs-on: ubuntu-latest
    steps: [{ run: echo dev }]
  deploy-prod:
    needs: deploy-dev
    runs-on: ubuntu-latest
    steps: [{ run: echo prod }]
`,
};

export function workflowFixture(name: FixtureName): Workflow {
  return parseWorkflow(FIXTURES[name]);
}

/** Writes a fixture to a folder under the system temp dir, for a test that runs a checker on a file. Returns its path. */
export function writeWorkflowFixture(folder: string, name: FixtureName): string {
  const file = path.join(folder, `${name}.yml`);
  fs.writeFileSync(file, FIXTURES[name]);
  return file;
}
