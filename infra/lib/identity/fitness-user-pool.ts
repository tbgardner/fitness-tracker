import { IFunction } from 'aws-cdk-lib/aws-lambda';
import { IKey } from 'aws-cdk-lib/aws-kms';
import {
  AccountRecovery,
  FeaturePlan,
  StringAttribute,
  UserPool,
  UserPoolClient,
  UserPoolEmail,
  VerificationEmailStyle,
} from 'aws-cdk-lib/aws-cognito';
import { Construct } from 'constructs';
import { DOMAIN, EnvironmentName, REGION } from '../config';

/**
 * The custom attribute with the accepted privacy-notice version (DES-001 D-7); Cognito names it `custom:privacy_version`.
 * Cognito allows at most 20 characters in a custom attribute name.
 */
export const PRIVACY_NOTICE_VERSION_ATTRIBUTE = 'privacy_version';

/** Password rule of SPEC-001/US-1.AC-4: at least 8 characters. */
export const PASSWORD_MIN_LENGTH = 8;

/**
 * DES-002 D-9: Cognito's subject "Verify your new account" with only the product name added. Cognito has one message
 * template for sign-up, new-code and reset codes, so this one subject covers the three.
 */
export const VERIFICATION_EMAIL_SUBJECT = 'Verify your new Fiare account';

/** ARCH-003 D-5: the prod account emails come from this address and name, sent through SES. */
export const SES_SENDER = { fromEmail: `no-reply@${DOMAIN}`, fromName: 'Fiare', sesRegion: REGION, sesVerifiedDomain: DOMAIN } as const;

export interface CustomEmailSender {
  /** The custom email-sender trigger (the dev code catcher, DES-001 §10). */
  readonly function: IFunction;
  /** The symmetric KMS key Cognito encrypts the codes with. */
  readonly key: IKey;
}

export interface FitnessUserPoolProps {
  readonly environmentName: EnvironmentName;
  /** Both stacks: Cognito calls this pre-sign-up trigger, which rejects a sign-up without the privacy-notice attribute (D-7). */
  readonly preSignUp?: IFunction;
  /** Dev stack only: Cognito calls this trigger instead of sending emails (DES-001 §10). Neither dev nor the other stacks use SES. */
  readonly customEmailSender?: CustomEmailSender;
  /** Prod stack only (ARCH-003 D-5): send the account emails through SES as "Fiare". Without it the pool uses Cognito's built-in email. */
  readonly sesSender?: boolean;
}

/**
 * COMP-4 identity and COMP-9 email (DES-001 D-7, §3.1): the Cognito user pool with email as the username, a 6-digit email
 * verification code, the password rule of SPEC-001/US-1.AC-4, the privacy-notice custom attribute, Cognito's built-in email and
 * password reset by an email code; and the two public app clients, mobile and web, with SRP sign-in (D-11) and "prevent user
 * existence errors" enabled.
 */
export class FitnessUserPool extends Construct {
  readonly userPool: UserPool;
  readonly mobileClient: UserPoolClient;
  readonly webClient: UserPoolClient;

  constructor(scope: Construct, id: string, props: FitnessUserPoolProps) {
    super(scope, id);
    this.userPool = new UserPool(this, 'UserPool', {
      userPoolName: `fitness-${props.environmentName}`,
      // FLC-045: the Lite plan. Without it AWS puts a new pool on Essentials, $0.015 per monthly active user past the free 10,000,
      // against Lite's $0.0055; the pool uses nothing that only Essentials has (passwordless, passkeys, email MFA, access-token
      // customisation, managed login). The acceptance tests sign up fresh dev users on every run, so this keeps SPEC-001/NFR-4.
      featurePlan: FeaturePlan.LITE,
      selfSignUpEnabled: true,
      // Email only: Cognito makes the email the username (UsernameAttributes), not an alias (DES-001 §3.1).
      signInAliases: { email: true },
      // One account per mailbox: `A@example.com` and `a@example.com` are the same user (SPEC-001/US-1.AC-5, Q-TASK-9-2).
      // Can't be changed without replacing the pool.
      signInCaseSensitive: false,
      autoVerify: { email: true },
      standardAttributes: { email: { required: true, mutable: true } },
      customAttributes: { [PRIVACY_NOTICE_VERSION_ATTRIBUTE]: new StringAttribute({ mutable: true }) },
      // Cognito's verification code has 6 digits.
      userVerification: { emailStyle: VerificationEmailStyle.CODE, emailSubject: VERIFICATION_EMAIL_SUBJECT },
      // Cognito can require a digit but not "any letter" (only lower case or upper case). The letter rule is enforced by the
      // COMP-1 validators before Cognito is called; this policy is the safety net of DES-001 §3.1 (PasswordRule, Q-TASK-9-1).
      passwordPolicy: {
        minLength: PASSWORD_MIN_LENGTH,
        requireDigits: true,
        requireLowercase: false,
        requireUppercase: false,
        requireSymbols: false,
      },
      accountRecovery: AccountRecovery.EMAIL_ONLY,
      email: props.sesSender ? UserPoolEmail.withSES(SES_SENDER) : UserPoolEmail.withCognito(),
      ...(props.customEmailSender && { customSenderKmsKey: props.customEmailSender.key }),
      lambdaTriggers: {
        ...(props.preSignUp && { preSignUp: props.preSignUp }),
        ...(props.customEmailSender && { customEmailSender: props.customEmailSender.function }),
      },
    });

    this.mobileClient = this.addAppClient('MobileClient', `fitness-${props.environmentName}-mobile`);
    this.webClient = this.addAppClient('WebClient', `fitness-${props.environmentName}-web`);
  }

  /** A public app client (no secret) with SRP sign-in, refresh-token revocation, no hosted UI or OAuth (D-11, §3.1). */
  private addAppClient(id: string, name: string): UserPoolClient {
    return this.userPool.addClient(id, {
      userPoolClientName: name,
      generateSecret: false,
      authFlows: { userSrp: true },
      preventUserExistenceErrors: true,
      enableTokenRevocation: true,
      disableOAuth: true,
    });
  }
}
