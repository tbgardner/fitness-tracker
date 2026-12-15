import {
  BEFORE_BRIEF_VERIFICATION_FIELDS,
  synthesisedTemplates,
  verificationTemplateFields,
} from './support/user-pool';
import { readRepoFile } from './support/repo';
import {
  androidLauncherFiles,
  androidManifestLabel,
  faviconFiles,
  indexHtml,
  iosAppIconFiles,
  iosDisplayName,
} from './support/resources';
import {
  Fixtures,
  makeFixtureFolder,
  runCheck,
  sizeLimit,
  writeColourLiteralSource,
  writeSizeFixtures,
} from './support/visual-refresh-script';
import * as fs from 'fs';
import * as path from 'path';

// Smoke tests of the infra harness for PLAN-002 (PLAN-002/TASK-5). They prove the support code works; they belong to no case.

describe('Infra harness: check-visual-refresh.sh fixtures', () => {
  let fixtures: Fixtures;
  beforeEach(() => {
    fixtures = makeFixtureFolder();
  });
  afterEach(() => fixtures.cleanup());

  test('harness: the size check passes just below 110% of the baseline and fails just above', () => {
    const baseline = 1000;
    const { baselineFile, justBelow, justAbove } = writeSizeFixtures(fixtures.folder, baseline);
    expect(sizeLimit(baseline)).toBe(1100);

    const below = runCheck('size', justBelow, baselineFile);
    expect([below.status, below.stdout]).toEqual([0, expect.stringContaining('size: ok')]);

    const above = runCheck('size', justAbove, baselineFile);
    expect([above.status, above.stderr]).toEqual([1, expect.stringContaining('size: FAIL')]);
  });

  test('harness: the colour literal fixture is a source file holding a colour literal', () => {
    const root = writeColourLiteralSource(fixtures.folder);
    const files: string[] = [];
    const walk = (d: string) =>
      fs.readdirSync(d, { withFileTypes: true }).forEach((e) => (e.isDirectory() ? walk(path.join(d, e.name)) : files.push(path.join(d, e.name))));
    walk(root);
    expect(files).toHaveLength(1);
    expect(fs.readFileSync(files[0], 'utf8')).toMatch(/Color\(0x[0-9A-Fa-f]+\)/);
  });
});

describe('Infra harness: user pool assertion', () => {
  test('harness: the verification message template fields are those recorded before PLAN-002', () => {
    const all = synthesisedTemplates();
    expect(Object.keys(all).sort()).toEqual(['fitness-dev', 'fitness-prod']);
    for (const [stack, template] of Object.entries(all)) {
      expect([stack, verificationTemplateFields(template)]).toEqual([stack, BEFORE_BRIEF_VERIFICATION_FIELDS]);
    }
  });
});

describe('Infra harness: resource readers', () => {
  test('harness: the readers return the values of the unchanged app', () => {
    expect(androidManifestLabel()).toBe('Fitness tracker');
    expect(iosDisplayName()).toBe('Fitness tracker');
    expect(indexHtml()).toEqual({ title: 'Fitness tracker', iconLinks: [] });
    expect(androidLauncherFiles()).toEqual([]);
    expect(iosAppIconFiles()).toEqual([]);
    expect(faviconFiles()).toEqual([]);
  });

  test('harness: the web size baseline and store ids are recorded', () => {
    expect(readRepoFile('.github', 'web-size-baseline.txt').trim()).toMatch(/^\d+$/);
    expect(readRepoFile('.github', 'store-ids.txt')).toContain('android.applicationId=io.github.tbgardner.fitness');
  });
});
