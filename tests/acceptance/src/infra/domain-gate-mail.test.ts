import { parse } from 'yaml';
import { allNeeds, deployWorkflow, workflowFixture, Workflow } from './support/deploy-workflow';
import { jobRuns, Run } from './support/workflow-condition';
import { readRepoFile } from './support/repo';
import { infraReadme, privacyPage } from './support/pages';
import { Resource, resourcesOf, synthesisedStacks } from './support/stacks';
import { flatten } from './support/domain';

// Infra level of TST-003 (PLAN-003/TASK-9): the deploy gate for prod (TC-6.3.1, TC-6.3.2), the mail resources and their
// regions (TC-3.1.2), the privacy page's contact (TST-003 TC-3.2.1) and the runbook (TC-5.4.1). Each test says which job, stack or file
// it read when it fails.

const CONTACT = 'contact@fiare.app';
const REGION = 'eu-central-1';

// ---- The deploy gate (ARCH-003 §3.1, CP-003/US-6.AC-3) ----------------------------------------------------------------------

const MAIN = 'refs/heads/main';

type RunOverrides = Partial<Omit<Run, 'results'>> & { results?: Record<string, string> };

/** A manual run from main that deploys code, with the results of the jobs before prod. */
function manualRun(over: RunOverrides = {}): Run {
  return {
    event: 'workflow_dispatch',
    ref: MAIN,
    changeClass: 'code',
    inputs: { deploy_prod: true, override_reason: '' },
    ...over,
    results: { changes: 'success', build: 'success', 'deploy-dev': 'success', 'acceptance-dev': 'success', ...over.results },
  };
}

/** What a workflow lacks of the gate: prod needs the acceptance job, which follows the dev deployment, and prod doesn't run after a failure. */
function gateProblems(workflow: Workflow): string[] {
  const problems: string[] = [];
  const needs = workflow.jobs['deploy-prod']?.needs ?? [];
  if (!needs.includes('acceptance-dev')) problems.push('deploy-prod does not need acceptance-dev');
  if (!needs.includes('deploy-dev')) problems.push('deploy-prod does not need deploy-dev');
  if (workflow.jobs['acceptance-dev'] && !allNeeds(workflow, 'acceptance-dev').includes('deploy-dev')) {
    problems.push('acceptance-dev does not wait for deploy-dev');
  }
  if (jobRuns(workflow, 'deploy-prod', manualRun({ results: { 'acceptance-dev': 'failure' } }))) {
    problems.push('deploy-prod runs after a failed acceptance-dev without an override');
  }
  return problems;
}

/** The text of a job of the deploy workflow: from its `  name:` line to the next job. */
function jobSource(job: string): string {
  const lines = readRepoFile('.github', 'workflows', 'deploy.yml').split('\n');
  const start = lines.findIndex((l) => l === `  ${job}:`);
  if (start < 0) return '';
  let end = lines.length;
  for (let i = start + 1; i < lines.length; i++) {
    if (/^  [A-Za-z][\w-]*:/.test(lines[i])) {
      end = i;
      break;
    }
  }
  return lines.slice(start, end).join('\n');
}

describe('TST-003 TC-6.3.1 a change that passed the dev end-to-end tests can be deployed to prod', () => {
  test('TST-003 TC-6.3.1 prod waits for the dev acceptance job of the same run and runs when it passed', () => {
    const wf = deployWorkflow();
    expect(gateProblems(wf)).toEqual([]);

    // The test job runs after the dev deployment of this run, in the dev environment, and runs the e2e level, in parts.
    expect(wf.jobs['acceptance-dev-tests'].needs).toContain('deploy-dev');
    expect(wf.jobs['acceptance-dev-tests'].environment).toBe('dev');
    expect(jobSource('acceptance-dev-tests')).toContain('e2eBrowserTest');

    // The acceptance job waits for all parts of it and judges the results of this run.
    expect(wf.jobs['acceptance-dev'].needs).toEqual(expect.arrayContaining(['deploy-dev', 'acceptance-dev-tests']));
    const job = jobSource('acceptance-dev');
    expect(job).toContain('pattern: dev-tests-*');
    expect(job).not.toContain('run-id:');
    expect(job).toContain('acceptance-gate.sh acceptance-results integration e2e');

    // The tests passed in this run, so prod is deployed (after the environment's approval).
    expect(jobRuns(wf, 'deploy-prod', manualRun())).toBe(true);
    expect(wf.jobs['deploy-prod'].environment).toBe('prod');
  });

  test('TST-003 TC-6.3.1 the check tells a workflow that waits for the dev tests from one that does not', () => {
    expect(gateProblems(workflowFixture('gated'))).toEqual([]);
    expect(gateProblems(workflowFixture('ungated'))).toEqual(expect.arrayContaining(['deploy-prod does not need acceptance-dev']));
  });
});

describe('TST-003 TC-6.3.2 a change whose dev end-to-end tests failed or did not run is not deployed to prod', () => {
  // The normal run: no override reason (Q-1: the emergency run is not this case).
  const notDeployed: Array<[string, RunOverrides]> = [
    ['a dev end-to-end test failed', { results: { 'acceptance-dev': 'failure' } }],
    ['the tests were cancelled', { results: { 'acceptance-dev': 'cancelled' } }],
    ['the tests did not run with that change (skipped)', { results: { 'acceptance-dev': 'skipped' } }],
    ['the dev deployment failed, so the tests did not run', { results: { 'deploy-dev': 'failure', 'acceptance-dev': 'skipped' } }],
    ['the dev deployment failed although the tests are reported as passed', { results: { 'deploy-dev': 'failure' } }],
    ['the run was cancelled', { cancelled: true }],
  ];

  test.each(notDeployed)('TST-003 TC-6.3.2 %s: prod is not deployed', (_name, over) => {
    expect(jobRuns(deployWorkflow(), 'deploy-prod', manualRun(over))).toBe(false);
  });

  test('TST-003 TC-6.3.2 a push never deploys prod, the tests passed or not', () => {
    const wf = deployWorkflow();
    for (const acceptance of ['success', 'failure', 'skipped']) {
      const run = manualRun({ event: 'push', results: { 'acceptance-dev': acceptance } });
      expect([acceptance, jobRuns(wf, 'deploy-prod', run)]).toEqual([acceptance, false]);
    }
  });

  test('TST-003 TC-6.3.2 the way round the tests is the documented manual input only, and it is empty by default', () => {
    const wf = deployWorkflow();
    expect(wf.dispatchInputs['override_reason'].default).toBe('');
    expect(wf.dispatchInputs['override_reason'].type).toBe('string');
    const failed = { 'acceptance-dev': 'failure' };
    const reason = { deploy_prod: true, override_reason: 'emergency' };
    // With a written reason a manual run deploys although the tests failed ...
    expect(jobRuns(wf, 'deploy-prod', manualRun({ results: failed, inputs: reason }))).toBe(true);
    // ... and a push can't carry a reason.
    expect(jobRuns(wf, 'deploy-prod', manualRun({ event: 'push', results: failed, inputs: reason }))).toBe(false);
  });

  test('TST-003 TC-6.3.2 a failing dev test fails the acceptance job: nothing in it lets a failure pass', () => {
    const doc: any = parse(readRepoFile('.github', 'workflows', 'deploy.yml'));
    for (const name of ['acceptance-dev-tests', 'acceptance-dev']) {
      const part = doc.jobs[name];
      expect([name, part['continue-on-error']]).toEqual([name, undefined]);
      for (const step of part.steps as any[]) {
        const label = String(step.name ?? step.run ?? step.uses);
        expect([name, label, step['continue-on-error']]).toEqual([name, label, undefined]);
      }
    }
    // A part of the tests that failed or was cancelled fails the acceptance job, whatever the results say.
    const steps: any[] = doc.jobs['acceptance-dev'].steps;
    const partFailed = steps.find((s) => String(s.if ?? '').includes("needs.acceptance-dev-tests.result != 'success'"));
    expect(String(partFailed?.run)).toContain('exit 1');
    expect(steps.some((s) => String(s.run ?? '').includes('acceptance-gate.sh acceptance-results integration e2e'))).toBe(true);
  });

  test('TST-003 TC-6.3.2 the check tells a gated workflow from an ungated one', () => {
    const run = manualRun({ results: { 'acceptance-dev': 'failure' } });
    expect(jobRuns(workflowFixture('gated'), 'deploy-prod', run)).toBe(false);
    expect(jobRuns(workflowFixture('ungated'), 'deploy-prod', run)).toBe(true);
  });
});

// ---- The mail resources and their regions (ARCH-003 D-6, CP-003/NFR-5) --------------------------------------------------------

const REGION_NAME = /\b(?:us|eu|ap|sa|ca|me|af|il)-(?:north|south|east|west|central|northeast|southeast|northwest|southwest)-\d\b/g;

interface Located {
  stack: string;
  region: string | undefined;
  id: string;
  resource: Resource;
}

function everyResource(type: string): Located[] {
  return synthesisedStacks().flatMap((s) =>
    Object.entries(resourcesOf(s.name, type)).map(([id, resource]) => ({ stack: s.name, region: s.region, id, resource })),
  );
}

/** Every region named in the text of the value, other than eu-central-1. */
function otherRegions(value: unknown): string[] {
  return [...new Set(JSON.stringify(value).match(REGION_NAME) ?? [])].filter((r) => r !== REGION);
}

const isForwarder = (f: Located) => String(f.resource.Properties?.Handler ?? '').includes('mailforwarder');

describe('TST-003 TC-3.1.2 the resources that receive and forward mail are in eu-central-1', () => {
  test('TST-003 TC-3.1.2 the receipt rule of the contact address, its bucket and its forwarder function are in eu-central-1', () => {
    const rules = everyResource('AWS::SES::ReceiptRule').filter((r) =>
      ([] as string[]).concat(r.resource.Properties?.Rule?.Recipients ?? []).includes(CONTACT),
    );
    expect(rules.map((r) => r.stack)).toContain('fitness-prod');

    for (const rule of rules) {
      expect([rule.stack, rule.region]).toEqual([rule.stack, REGION]);
      expect(otherRegions(rule.resource)).toEqual([]);
      const actions: any[] = rule.resource.Properties?.Rule?.Actions ?? [];
      // The rule stores the message and calls the function; it does nothing else with it.
      expect(actions.every((a) => a.S3Action !== undefined || a.LambdaAction !== undefined)).toBe(true);

      // The bucket: in the rule's stack, so in the same region.
      const bucketIds = actions.map((a) => a.S3Action?.BucketName?.Ref).filter((x) => x !== undefined);
      expect(bucketIds).toHaveLength(1);
      expect([rule.stack, bucketIds[0], resourcesOf(rule.stack, 'AWS::S3::Bucket')[bucketIds[0]]?.Type]).toEqual([
        rule.stack,
        bucketIds[0],
        'AWS::S3::Bucket',
      ]);

      // The function: the forwarder, in the same stack.
      const functionIds = actions.map((a) => a.LambdaAction?.FunctionArn?.['Fn::GetAtt']?.[0]).filter((x) => x !== undefined);
      expect(functionIds).toHaveLength(1);
      const fn = resourcesOf(rule.stack, 'AWS::Lambda::Function')[functionIds[0]];
      expect(String(fn?.Properties?.Handler)).toContain('mailforwarder');
      expect(otherRegions(fn)).toEqual([]);
    }

    // The MX record of the domain points at SES receiving of this region and no other.
    const records = everyResource('AWS::Route53::RecordSet').filter((r) => r.resource.Properties?.Type === 'MX');
    const inbound = records.filter((r) => flatten(r.resource.Properties?.ResourceRecords ?? []).includes('inbound-smtp'));
    expect(inbound.length).toBeGreaterThan(0);
    for (const r of inbound) expect(flatten(r.resource.Properties?.ResourceRecords)).toContain(`inbound-smtp.${REGION}.amazonaws.com`);
  });

  test('TST-003 TC-3.1.2 no mail resource is in a stack outside eu-central-1', () => {
    for (const stack of synthesisedStacks().filter((s) => s.region !== REGION)) {
      const types = Object.values(stack.template.toJSON().Resources as Record<string, Resource>).map((r) => r.Type);
      // What handles mail: SES resources and the forwarder. DNS records and certificates handle none (ARCH-003 D-1, D-2).
      const mailTypes = types.filter((t) => t.startsWith('AWS::SES::'));
      expect([stack.name, mailTypes]).toEqual([stack.name, []]);
      const forwarders = everyResource('AWS::Lambda::Function').filter((f) => f.stack === stack.name && isForwarder(f));
      expect([stack.name, forwarders.length]).toEqual([stack.name, 0]);
    }
    // And a receipt rule exists, in eu-central-1 only (an app without one would pass the loop above for nothing).
    const rules = everyResource('AWS::SES::ReceiptRule');
    expect(rules.length).toBeGreaterThan(0);
    expect(rules.every((r) => r.region === REGION)).toBe(true);
  });

  test('TST-003 TC-3.1.2 the forwarder reaches no region but eu-central-1 and passes the mail on to no other service', () => {
    const forwarders = everyResource('AWS::Lambda::Function').filter(isForwarder);
    expect(forwarders).toHaveLength(1);
    const [forwarder] = forwarders;
    expect([forwarder.stack, forwarder.region]).toEqual([forwarder.stack, REGION]);
    // Only the policies attached to the forwarder's own role.
    const roleId = forwarder.resource.Properties?.Role?.['Fn::GetAtt']?.[0];
    expect(roleId).toBeDefined();
    const policies = everyResource('AWS::IAM::Policy')
      .filter((p) => p.stack === forwarder.stack && ([] as any[]).concat(p.resource.Properties?.Roles ?? []).some((r) => r?.Ref === roleId))
      .map((p) => p.resource);
    expect(policies.length).toBeGreaterThan(0);
    const text = JSON.stringify([policies, forwarder.resource]);
    // The only address it needs comes from the parameter in the same region.
    expect(text).toContain('/fiare/prod/contact-forward-to');
    expect(otherRegions([policies, forwarder.resource])).toEqual([]);
    // No topic subscription by email carries the mail on, and the function's environment holds no address.
    const emailSubscriptions = everyResource('AWS::SNS::Subscription').filter((s) => JSON.stringify(s.resource).includes('"email'));
    expect(emailSubscriptions.filter((s) => s.stack === forwarder.stack)).toEqual([]);
    expect(JSON.stringify(forwarder.resource.Properties?.Environment ?? {})).not.toContain('@');
  });
});

// ---- The privacy page (ARCH-003 D-8, CP-003/US-3.AC-2) --------------------------------------------------------------------

const EMAIL = /[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/g;

describe('TST-003 TC-3.2.1 the privacy notice names the contact address and no personal address', () => {
  test('TST-003 TC-3.2.1 the contact is contact@fiare.app as text and as a mail link, and it is the only email address on the page', () => {
    const page = privacyPage();

    // As text.
    expect(page.text).toContain(CONTACT);

    // As a mail link: every mailto link goes to that address and shows it.
    const withoutComments = page.html.replace(/<!--[\s\S]*?-->/g, '');
    const anchors = [...withoutComments.matchAll(/<a\b[^>]*href\s*=\s*"mailto:([^"?]*)[^"]*"[^>]*>([\s\S]*?)<\/a>/gi)];
    expect(anchors.length).toBeGreaterThan(0);
    for (const [, target, label] of anchors) {
      expect(target.toLowerCase()).toBe(CONTACT);
      expect(label.replace(/<[^>]*>/g, '').trim().toLowerCase()).toBe(CONTACT);
    }

    // No other address anywhere in the file: text, links, attributes, comments and encoded forms.
    const decoded = page.html.replace(/&#0*64;|&#x0*40;|&commat;/gi, '@');
    expect([...new Set([...decoded.matchAll(EMAIL)].map((m) => m[0].toLowerCase()))]).toEqual([CONTACT]);
    expect(page.emailAddresses).toEqual([CONTACT]);
  });
});

// ---- The runbook (ARCH-003 §10, CP-003/US-5.AC-4) -------------------------------------------------------------------------

const MONTH = '(?:January|February|March|April|May|June|July|August|September|October|November|December)';
const DATE = new RegExp(`\\b\\d{4}-\\d{2}-\\d{2}\\b|\\b${MONTH}\\s+\\d{1,2},?\\s+\\d{4}\\b|\\b\\d{1,2}\\s+${MONTH}\\s+\\d{4}\\b`, 'i');
const MONEY = /\$\s?\d+(?:[.,]\d{1,2})?|\b\d+(?:[.,]\d{1,2})?\s?(?:USD|dollars?)\b|\bUSD\s?\d+(?:[.,]\d{1,2})?/i;

describe('TST-003 TC-5.4.1 the runbook states the domain renewal date and fee and the expected cost alert', () => {
  test('TST-003 TC-5.4.1 the Domain section of infra/README.md gives the renewal date, the yearly fee and the alert in the billing month', () => {
    const readme = infraReadme();
    const title = Object.keys(readme.sections).find((t) => t.trim().toLowerCase() === 'domain');
    expect(title).toBeDefined();
    const section = readme.sections[title!];
    // Paragraphs, list items and sentences, so a date and a fee are read from the line that talks about them.
    const parts = section.split(/\n\s*\n|\n(?=\s*[-*]\s)|(?<=[.!?])\s+(?=[A-Z])/).map((p) => p.replace(/\s+/g, ' ').trim());

    expect(parts.filter((p) => /renew/i.test(p) && DATE.test(p))).not.toEqual([]);
    expect(parts.filter((p) => /fee|cost|price/i.test(p) && /year|annual/i.test(p) && MONEY.test(p))).not.toEqual([]);
    expect(parts.filter((p) => /alert/i.test(p) && /(expected to|will|should)\s+fire|fires/i.test(p) && /bill/i.test(p))).not.toEqual([]);
  });
});
