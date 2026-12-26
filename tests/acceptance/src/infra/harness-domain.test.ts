import { execFileSync } from 'child_process';
import * as fs from 'fs';
import * as os from 'os';
import * as path from 'path';
import { infraReadme, privacyPage, splitSections } from './support/pages';
import { searchRepository, isTestOrRecord } from './support/search';
import { resourcesOf, stackNamed, stackNames, stackRegion } from './support/stacks';
import { allNeeds, conditionMentions, deployWorkflow, workflowFixture } from './support/deploy-workflow';

// Smoke tests of the infra harness for PLAN-003 (PLAN-003/TASK-2). They prove the support code works the way the infra cases of
// TST-003 will use it; they belong to no case.

describe('Infra harness: synthesised stacks', () => {
  test('harness: the app synthesises, a stack resource and its region are read', () => {
    expect(stackNames()).toEqual(expect.arrayContaining(['fitness-dev', 'fitness-prod']));
    const pools = resourcesOf('fitness-dev', 'AWS::Cognito::UserPool');
    expect(Object.keys(pools)).toHaveLength(1);
    expect(stackRegion('fitness-dev')).toBe('eu-central-1');
    expect(stackNamed('fitness-prod').template.toJSON().Resources).toBeDefined();
    expect(() => stackNamed('no-such-stack')).toThrow(/fitness-dev/);
  });
});

describe('Infra harness: page and README readers', () => {
  test('harness: the privacy page version and addresses, and the README sections, are read', () => {
    const page = privacyPage();
    expect(page.version).toMatch(/^\d{4}-\d{2}-\d{2}$/);
    expect(page.text).toContain('Privacy notice');
    expect(page.emailAddresses.every((a) => a.includes('@'))).toBe(true);
    const readme = infraReadme();
    expect(Object.keys(readme.sections).length).toBeGreaterThan(0);
  });

  test('harness: README sections split by heading, ignoring headings in code fences', () => {
    const sections = splitSections('# A\none\n## B\ntwo\n```\n# not a heading\n```\n# C\nthree\n');
    expect(sections['A']).toContain('two');
    expect(sections['B']).toContain('# not a heading');
    expect(sections['C']).toBe('three');
  });
});

describe('Infra harness: repository search', () => {
  test('harness: the search skips tests and sdlc records and reports file and line', () => {
    expect(isTestOrRecord('sdlc/artifacts/x.md')).toBe(true);
    expect(isTestOrRecord('tests/acceptance/src/a.kt')).toBe(true);
    expect(isTestOrRecord('infra/test/app.test.ts')).toBe(true);
    expect(isTestOrRecord('infra/lib/config.ts')).toBe(false);
    expect(isTestOrRecord('app/src/wasmJsTest/kotlin/Fake.kt')).toBe(true);
    expect(isTestOrRecord('shared/src/androidUnitTest/kotlin/Fake.kt')).toBe(true);

    const root = fs.mkdtempSync(path.join(os.tmpdir(), 'search-'));
    try {
      const write = (rel: string, text: string) => {
        fs.mkdirSync(path.dirname(path.join(root, rel)), { recursive: true });
        fs.writeFileSync(path.join(root, rel), text);
      };
      write('app/Config.kt', 'a\nval url = "https://x.execute-api.example"\n');
      write('app/ConfigTest.kt', 'execute-api');
      write('sdlc/records.md', 'execute-api');
      write('tests/a.ts', 'execute-api');
      write('infra/test/b.ts', 'execute-api');
      write('node_modules/m/index.js', 'execute-api');
      expect(searchRepository(/execute-api/, { root })).toEqual([
        { file: 'app/Config.kt', line: 2, text: 'val url = "https://x.execute-api.example"' },
      ]);
    } finally {
      fs.rmSync(root, { recursive: true, force: true });
    }
  });

  test('harness: in a git work tree the search reads tracked files only', () => {
    const root = fs.mkdtempSync(path.join(os.tmpdir(), 'search-git-'));
    try {
      const write = (rel: string, text: string) => {
        fs.mkdirSync(path.dirname(path.join(root, rel)), { recursive: true });
        fs.writeFileSync(path.join(root, rel), text);
      };
      const git = (...args: string[]) => execFileSync('git', args, { cwd: root, stdio: 'ignore' });
      git('init', '-q');
      write('.gitignore', '.sdlc/\nbuild/\n');
      write('app/Config.kt', 'execute-api\n');
      write('.sdlc/packet.md', 'execute-api');
      write('build/out.txt', 'execute-api');
      write('notes.txt', 'execute-api'); // untracked, not ignored
      git('add', '.gitignore', 'app/Config.kt');
      expect(searchRepository(/execute-api/, { root }).map((h) => h.file)).toEqual(['app/Config.kt']);
    } finally {
      fs.rmSync(root, { recursive: true, force: true });
    }
  });

  test('harness: the repository search runs over the repository', () => {
    expect(searchRepository(/FitnessStack/).map((h) => h.file)).toContain('infra/bin/fitness.ts');
  });
});

describe('Infra harness: deploy workflow reader', () => {
  test('harness: the deploy workflow jobs, needs, conditions and manual inputs are read', () => {
    const wf = deployWorkflow();
    expect(wf.jobOrder).toEqual(expect.arrayContaining(['deploy-dev', 'acceptance-dev', 'deploy-prod']));
    expect(wf.jobs['deploy-prod'].needs).toEqual(expect.arrayContaining(['deploy-dev', 'acceptance-dev']));
    expect(allNeeds(wf, 'deploy-prod')).toContain('build');
    expect(conditionMentions(wf, 'deploy-prod', "needs.acceptance-dev.result == 'success'", 'inputs.override_reason')).toBe(true);
    expect(wf.jobs['deploy-prod'].environment).toBe('prod');
    // FLC-082: PLAN-004/TASK-14 adds dev_web_real_providers (the manual real-account checks on dev, ARCH-004 §10.2); before it merges
    // the workflow doesn't have that input. Any other added or missing input fails.
    const realProviders = 'dev_web_real_providers' in wf.dispatchInputs ? ['dev_web_real_providers'] : [];
    expect(Object.keys(wf.dispatchInputs).sort()).toEqual(['deploy_prod', ...realProviders, 'override_reason']);
    expect(wf.dispatchInputs['override_reason'].default).toBe('');
  });

  test('harness: the fixtures tell a gated prod job from an ungated one', () => {
    const gated = workflowFixture('gated');
    expect(allNeeds(gated, 'deploy-prod')).toEqual(['deploy-dev', 'acceptance-dev']);
    expect(conditionMentions(gated, 'deploy-prod', "needs.acceptance-dev.result == 'success'")).toBe(true);
    expect(Object.keys(gated.dispatchInputs)).toEqual(['deploy_prod', 'override_reason']);

    const ungated = workflowFixture('ungated');
    expect(allNeeds(ungated, 'deploy-prod')).toEqual(['deploy-dev']);
    expect(ungated.jobs['deploy-prod'].condition).toBeUndefined();
    expect(() => allNeeds(ungated, 'nope')).toThrow(/deploy-prod/);
  });
});
