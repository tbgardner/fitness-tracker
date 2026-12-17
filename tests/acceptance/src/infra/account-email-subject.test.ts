import {
  BEFORE_BRIEF_VERIFICATION_FIELDS,
  synthesisedTemplates,
  VerificationTemplateFields,
  verificationTemplateFields,
} from './support/user-pool';
import { androidApplicationId, iosBundleIds, recordedStoreIds } from './support/store-ids';
import { runCheck } from './support/visual-refresh-script';

// Infra level (TST-002 levels: infra): the account emails' subject and the store ids (DES-002 D-9). The dev stack sends no
// email (DES-001 §10), so the message template of the synthesised user pool is checked. Cognito uses one message template
// for the sign-up, new-code and reset-code emails, so the three subject cases share one assertion (DES-002 §13).
// Case IDs also exist in TST-001, so names start with TST-002.

/** The mode of check-visual-refresh.sh that checks the store ids (DES-002 D-10 check 4); the name is Q-TASK-13-1. */
const STORE_IDS_MODE = 'ids';

const NEW_SUBJECT = 'Verify your new Liftbook account';

/** The subject of every stack's one message template. */
function subjects(): Array<[string, VerificationTemplateFields]> {
  const all = Object.entries(synthesisedTemplates()).map(([name, t]): [string, VerificationTemplateFields] => [name, verificationTemplateFields(t)]);
  expect(all.map(([name]) => name).sort()).toEqual(['fitness-dev', 'fitness-prod']);
  return all;
}

/** The one assertion on the single message template: the subject names Liftbook and not "Fitness tracker". */
function expectLiftbookSubject() {
  for (const [stack, fields] of subjects()) {
    for (const subject of [fields.emailSubject, fields.emailVerificationSubject]) {
      expect([stack, subject]).toEqual([stack, NEW_SUBJECT]);
      expect([stack, subject?.includes('Liftbook')]).toEqual([stack, true]);
      expect([stack, subject?.includes('Fitness tracker')]).toEqual([stack, false]);
    }
  }
}

/** The template fields of the three emails equal the recorded ones, except for the subject (the sender included). */
function expectOnlySubjectChanged() {
  const expected = { ...BEFORE_BRIEF_VERIFICATION_FIELDS, emailSubject: NEW_SUBJECT, emailVerificationSubject: NEW_SUBJECT };
  for (const [stack, fields] of subjects()) expect([stack, fields]).toEqual([stack, expected]);
}

describe('Account emails: infra', () => {
  test('TST-002 TC-9.3.1 the sign-up email names Liftbook in the subject and not "Fitness tracker"', expectLiftbookSubject);
  test('TST-002 TC-9.3.2 the password reset email names Liftbook in the subject and not "Fitness tracker"', expectLiftbookSubject);
  test('TST-002 TC-9.3.3 the new verification code email names Liftbook in the subject and not "Fitness tracker"', expectLiftbookSubject);

  test('TST-002 TC-9.5.1 the sign-up email differs from the recorded one only in the subject', expectOnlySubjectChanged);
  test('TST-002 TC-9.5.2 the new verification code email differs from the recorded one only in the subject', expectOnlySubjectChanged);
  test('TST-002 TC-9.5.3 the password reset email differs from the recorded one only in the subject', expectOnlySubjectChanged);
});

describe('Store ids: infra', () => {
  test('TST-002 TC-9.7.1 the Android package name and the iOS bundle id are unchanged', () => {
    // The D-10 store-ids check of check-visual-refresh.sh passes on the repository (PLAN-002/TASK-15 adds it; mode name: Q-TASK-13-1).
    const check = runCheck(STORE_IDS_MODE);
    expect([check.status, check.stderr]).toEqual([0, expect.not.stringContaining('usage:')]);

    const recorded = recordedStoreIds();
    expect(recorded.androidApplicationId).toBeDefined();
    expect(recorded.iosBundleId).toBeDefined();
    expect(androidApplicationId()).toBe(recorded.androidApplicationId);
    const bundleIds = iosBundleIds();
    expect(bundleIds.length).toBeGreaterThan(0);
    for (const id of bundleIds) expect(id).toBe(recorded.iosBundleId);
  });
});
