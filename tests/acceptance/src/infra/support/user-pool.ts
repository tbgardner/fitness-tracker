import { Template } from 'aws-cdk-lib/assertions';
import { buildApp } from '../../../../../infra/bin/fitness';

// The synthesised Cognito user pool, read for the account emails (DES-002 D-9). The dev stack sends no email (DES-001 §10), so
// the message template is checked in the synthesised template.

type Resource = { Type: string; Properties?: Record<string, any> };

/**
 * The synthesised templates of every environment stack, by stack name. The edge stacks (ARCH-003 D-2, us-east-1) hold only a
 * CloudFront certificate and no user pool, so they are left out: this reader looks for the pool.
 */
export function synthesisedTemplates(): Record<string, Template> {
  const result: Record<string, Template> = {};
  for (const stack of buildApp().synth().stacks) {
    if (stack.stackName.endsWith('-edge')) continue;
    result[stack.stackName] = Template.fromJSON(stack.template);
  }
  return result;
}

/** The properties of the stack's one user pool. */
export function userPoolProperties(template: Template): Record<string, any> {
  const pools = Object.values(template.toJSON().Resources as Record<string, Resource>).filter(
    (r) => r.Type === 'AWS::Cognito::UserPool',
  );
  if (pools.length !== 1) throw new Error(`Expected one user pool, found ${pools.length}`);
  return pools[0].Properties ?? {};
}

/** The template fields of the verification message: Cognito uses one template for sign-up, new-code and reset codes. */
export interface VerificationTemplateFields {
  emailSubject: string | undefined;
  emailMessage: string | undefined;
  smsMessage: string | undefined;
  defaultEmailOption: string | undefined;
  emailVerificationSubject: string | undefined;
  emailVerificationMessage: string | undefined;
  emailSendingAccount: string | undefined;
  from: string | undefined;
  replyToEmailAddress: string | undefined;
}

export function verificationTemplateFields(template: Template): VerificationTemplateFields {
  const pool = userPoolProperties(template);
  const message = pool.VerificationMessageTemplate ?? {};
  const email = pool.EmailConfiguration ?? {};
  return {
    emailSubject: message.EmailSubject,
    emailMessage: message.EmailMessage,
    smsMessage: message.SmsMessage,
    defaultEmailOption: message.DefaultEmailOption,
    emailVerificationSubject: pool.EmailVerificationSubject,
    emailVerificationMessage: pool.EmailVerificationMessage,
    emailSendingAccount: email.EmailSendingAccount,
    from: email.From,
    replyToEmailAddress: email.ReplyToEmailAddress,
  };
}

/**
 * The template fields as they are before PLAN-002 (recorded from the unchanged app, DES-002 D-9 and TST-002 test_data).
 * A later task that sets the subject to "Verify your new Fiare account" changes `emailSubject` and
 * `emailVerificationSubject` only: every other field stays as it is here, except the prod stack's sender fields, which
 * PLAN-003/TASK-26 changed (PROD_SENDER_FIELDS).
 */
export const BEFORE_BRIEF_VERIFICATION_FIELDS: VerificationTemplateFields = {
  emailSubject: 'Verify your new account',
  emailMessage: 'The verification code to your new account is {####}',
  smsMessage: 'The verification code to your new account is {####}',
  defaultEmailOption: 'CONFIRM_WITH_CODE',
  emailVerificationSubject: 'Verify your new account',
  emailVerificationMessage: 'The verification code to your new account is {####}',
  emailSendingAccount: 'COGNITO_DEFAULT',
  from: undefined,
  replyToEmailAddress: undefined,
};

/**
 * The prod stack's sender fields since PLAN-003/TASK-26: prod sends through SES as "Fiare" (ARCH-003 D-5, and the Sender row
 * of §3.1). `DEVELOPER` is Cognito's name for sending through the account's own SES. Dev has none of it.
 */
export const PROD_SENDER_FIELDS: Pick<VerificationTemplateFields, 'emailSendingAccount' | 'from'> = {
  emailSendingAccount: 'DEVELOPER',
  from: 'Fiare <no-reply@fiare.app>',
};
