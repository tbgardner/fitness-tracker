import { appPrivacyNoticeVersion, privacyPage } from './support/pages';

// Infra level (TST-006 levels: infra): a read of web/privacy/privacy.html and of the app's PRIVACY_NOTICE_VERSION (ARCH-006 §3.2, CP-006/US-8.AC-1).

/** The version date of the notice before this change (CP-006/US-8.AC-2: the notice of 2026-12-26). A new version has a later date. */
const PREVIOUS_VERSION = '2026-12-26';

/** The entry "Training data" as ARCH-006 §3.2 gives it, with the set times also recorded with the rest timer off (FLC-169). */
const TRAINING_DATA =
  'Training data: your workouts (date and time, exercises, sets, repetitions, weights and the time you finished each set), ' +
  'the exercises you create (name and muscle groups) and your rest settings (whether the rest timer is on and the rest times you chose). ' +
  'Your personal records are calculated from your workouts.';

describe('TST-006 TC-8.1.1 the privacy notice names the set times and the rest settings', () => {
  test('TST-006 TC-8.1.1 the notice names the time each set was finished and the rest settings, and is a later version that new accounts accept', () => {
    const page = privacyPage();

    // It names the time at which each set was finished and the rest settings among the training data.
    expect(page.text).toContain(TRAINING_DATA);
    expect(page.text).toMatch(/the time you finished each set/);
    expect(page.text).toMatch(/your rest settings \(whether the rest timer is on and the rest times you chose\)/);

    // Its version date is later than 2026-12-26 (the date itself is not fixed here: a later change may bring a later one).
    expect(page.version).toMatch(/^\d{4}-\d{2}-\d{2}$/);
    expect(page.version! > PREVIOUS_VERSION).toBe(true);
    expect(page.versionLine).toBe(page.version);

    // New accounts accept that version: the app's PRIVACY_NOTICE_VERSION, which the sign-up sends, is the file's.
    expect(appPrivacyNoticeVersion()).toBe(page.version);
  });
});
