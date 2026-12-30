import { appPrivacyNoticeVersion, parsePrivacyPage, privacyPage } from './support/pages';

// Smoke tests of the infra harness for PLAN-006 (PLAN-006/TASK-7). They prove that the text and the version of the privacy notice
// are read from the file; they belong to no case and assert nothing of what this change adds to the notice.

describe('Infra harness: the privacy notice read from web/privacy/privacy.html', () => {
  test('harness: the text and the version are read from the file', () => {
    const page = privacyPage();

    expect(page.text).toContain('Privacy notice');
    expect(page.text.length).toBeGreaterThan(0);
    expect(page.version).toMatch(/^\d{4}-\d{2}-\d{2}$/);
    expect(page.versionLine).toBe(page.version);
    expect(Object.keys(page.sections).length).toBeGreaterThan(0);
  });

  test('harness: the version of the file is the version the app asks new accounts to accept', () => {
    expect(appPrivacyNoticeVersion()).toBe(privacyPage().version);
  });

  test('harness: a page given as text is read the same way, without comments, scripts and tags', () => {
    const page = parsePrivacyPage(
      [
        '<!-- <meta name="privacy-notice-version" content="1999-01-01"> -->',
        '<meta name="privacy-notice-version" content="2030-02-03">',
        '<h1>Privacy notice</h1><p>Version 2030-02-03</p>',
        '<script>var hidden = 1;</script>',
        '<h2>What we keep</h2><p>The <b>time</b> of a set.</p><p>Rest&nbsp;settings.</p>',
      ].join('\n'),
    );

    expect(page.version).toBe('2030-02-03');
    expect(page.versionLine).toBe('2030-02-03');
    expect(page.sections['What we keep']).toEqual(['The time of a set.', 'Rest settings.']);
    expect(page.text).not.toContain('hidden');
    expect(page.text).not.toContain('1999');
  });
});
