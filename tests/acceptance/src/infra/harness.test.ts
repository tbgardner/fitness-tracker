import {
  BEFORE_BRIEF_VERIFICATION_FIELDS,
  PROD_SENDER_FIELDS,
  VerificationTemplateFields,
  synthesisedTemplates,
  verificationTemplateFields,
} from './support/user-pool';
import { readRepoFile } from './support/repo';
import { appPrivacyNoticeVersion, privacyPage } from './support/pages';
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
  test('harness: the verification message template fields are the recorded fields with the Fiare subject', () => {
    const subject = 'Verify your new Fiare account';
    const dev = { ...BEFORE_BRIEF_VERIFICATION_FIELDS, emailSubject: subject, emailVerificationSubject: subject };
    const expected: Record<string, VerificationTemplateFields> = {
      'fitness-dev': dev,
      'fitness-prod': { ...dev, ...PROD_SENDER_FIELDS },
    };
    const all = synthesisedTemplates();
    expect(Object.keys(all).sort()).toEqual(['fitness-dev', 'fitness-prod']);
    for (const [stack, template] of Object.entries(all)) {
      expect([stack, verificationTemplateFields(template)]).toEqual([stack, expected[stack]]);
    }
  });
});

describe('Infra harness: resource readers', () => {
  test('harness: the readers return the Fiare name and the app icon files', () => {
    expect(androidManifestLabel()).toBe('Fiare');
    expect(iosDisplayName()).toBe('Fiare');
    expect(indexHtml()).toEqual({ title: 'Fiare', iconLinks: ['favicon.svg', 'favicon.png'] });
    expect(androidLauncherFiles()).toEqual([
      'app/src/androidMain/res/drawable/ic_launcher_foreground.xml',
      'app/src/androidMain/res/drawable/ic_launcher_monochrome.xml',
      'app/src/androidMain/res/mipmap-anydpi-v26/ic_launcher.xml',
      'app/src/androidMain/res/mipmap-anydpi-v26/ic_launcher_round.xml',
      'app/src/androidMain/res/values/ic_launcher_background.xml',
    ]);
    expect(iosAppIconFiles()).toEqual([
      'iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png',
      'iosApp/iosApp/Assets.xcassets/AppIcon.appiconset/Contents.json',
    ]);
    expect(faviconFiles()).toEqual(['app/src/wasmJsMain/resources/favicon.png', 'app/src/wasmJsMain/resources/favicon.svg']);
  });

  test('harness: the web size baseline and store ids are recorded', () => {
    expect(readRepoFile('.github', 'web-size-baseline.txt').trim()).toMatch(/^\d+$/);
    expect(readRepoFile('.github', 'store-ids.txt')).toContain('android.applicationId=io.github.tbgardner.fitness');
  });
});

describe('Infra harness: privacy page and app constant readers', () => {
  test('harness: the readers return the page version, its sections and the app constant', () => {
    const page = privacyPage();
    expect(page.version).toMatch(/^\d{4}-\d{2}-\d{2}$/);
    expect(page.versionLine).toBe(page.version);
    expect(Object.keys(page.sections)).toEqual(expect.arrayContaining(['Who is responsible', 'Your rights']));
    expect(page.sections['Who is responsible'].length).toBeGreaterThan(0);
    expect(page.sections['Who is responsible'][0]).not.toMatch(/[<>]/);
    expect(appPrivacyNoticeVersion()).toBe(page.version);
  });
});
