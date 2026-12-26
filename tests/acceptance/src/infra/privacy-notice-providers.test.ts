import { appPrivacyNoticeVersion, privacyPage } from './support/pages';

// Infra level (TST-004 levels: infra): a read of web/privacy/privacy.html and of the app's PRIVACY_NOTICE_VERSION (ARCH-004 D-10).

/** The version date of the notice before ARCH-004 D-10 (PLAN-003/TASK-27). A new version has a later date. */
const PREVIOUS_VERSION = '2026-12-25';
const HEADING = 'Signing in with Apple or Google';

describe('TST-004 TC-5.6.1 the privacy notice names Apple and Google', () => {
  test('TST-004 TC-5.6.1 the notice is a new version with a new date and says what Apple and Google are used for', () => {
    const page = privacyPage();

    // A new version with a new date: later than the previous one, in the meta tag and the "Version" line, and the app's constant is the same.
    expect(page.version).toMatch(/^\d{4}-\d{2}-\d{2}$/);
    expect(page.version! > PREVIOUS_VERSION).toBe(true);
    expect(page.versionLine).toBe(page.version);
    expect(appPrivacyNoticeVersion()).toBe(page.version);

    // The section and its paragraph are present.
    expect(Object.keys(page.sections)).toContain(HEADING);
    const paragraph = (page.sections[HEADING] ?? []).join(' ');
    expect(paragraph.length).toBeGreaterThan(0);

    // It names Apple and Google and says what they are used for: signing in.
    expect(paragraph).toMatch(/\bApple\b/);
    expect(paragraph).toMatch(/\bGoogle\b/);
    expect(paragraph).toMatch(/sign (you )?in/i);

    // Fiare takes only the email address and the provider's id from them.
    expect(paragraph).toMatch(/only your email address and your Apple or Google user id/i);

    // From Apple also a token, kept only to end its access to the user's Apple account when they delete their Fiare account.
    expect(paragraph).toMatch(/from Apple it also keeps a token/i);
    expect(paragraph).toMatch(/only to end Fiare's access to your Apple account when you delete your Fiare account/i);
  });
});
