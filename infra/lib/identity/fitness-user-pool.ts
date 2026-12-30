import { Effect, Policy, PolicyStatement, ServicePrincipal } from 'aws-cdk-lib/aws-iam';
import { IFunction } from 'aws-cdk-lib/aws-lambda';
import { IKey } from 'aws-cdk-lib/aws-kms';
import { Duration, Fn, SecretValue, Stack } from 'aws-cdk-lib';
import { ICertificate } from 'aws-cdk-lib/aws-certificatemanager';
import {
  AccountRecovery,
  CfnUserPool,
  FeaturePlan,
  ManagedLoginVersion,
  OAuthScope,
  ProviderAttribute,
  StringAttribute,
  UserPool,
  UserPoolClient,
  UserPoolClientIdentityProvider,
  UserPoolDomain,
  UserPoolEmail,
  UserPoolIdentityProviderApple,
  UserPoolIdentityProviderGoogle,
  UserPoolIdentityProviderOidc,
  OidcAttributeRequestMethod,
  VerificationEmailStyle,
} from 'aws-cdk-lib/aws-cognito';
import { ARecord, IHostedZone, RecordTarget } from 'aws-cdk-lib/aws-route53';
import { CloudFrontTarget } from 'aws-cdk-lib/aws-route53-targets';
import { Construct, IDependable } from 'constructs';
import { DOMAIN, EnvironmentName, REGION } from '../config';
import { backendLambdaCode } from './email/backend-code';
import { InboundFederation, environmentTable } from './inbound-federation';
import { PRE_SIGN_UP_POOL_ACTIONS } from './pre-sign-up';
import { TEST_PROVIDER_CLIENT_ID, TestProvider } from './test-provider/test-provider';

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

/** ARCH-004 D-9: the two secrets made by hand in Secrets Manager (eu-central-1), referred to by name only. JSON fields: see below. */
export const GOOGLE_SECRET_NAME = 'fiare/identity/google';
export const APPLE_SECRET_NAME = 'fiare/identity/apple';

/** ARCH-004 D-7: where a mobile sign-in returns to (Android and iOS). The web app returns to its own root address. */
export const MOBILE_CALLBACK_URL = 'fiare://auth/callback';

/** ARCH-004 D-11: the sign-in start page's path on the web address; its address is the only sign-out address of both clients. */
export const SIGN_IN_START_PATH = 'sign-in-start.html';

/**
 * A field of a secret as a Secrets Manager dynamic reference (`{{resolve:secretsmanager:name:SecretString:field::}}`).
 * CloudFormation reads it at deploy time; the template and the repository never hold the value (ARCH-004 D-9).
 */
function secretField(name: string, field: string): SecretValue {
  return SecretValue.secretsManager(name, { jsonField: field });
}

/** ARCH-004 D-8: the names of the two OpenID Connect providers of the stand-in. Cognito prefixes their user names with `<name>_`. */
export const TEST_APPLE_PROVIDER_NAME = 'TestApple';
export const TEST_GOOGLE_PROVIDER_NAME = 'TestGoogle';
/** The placeholder the stand-in's providers get as client secret. */
const TEST_PROVIDER_CLIENT_SECRET_PLACEHOLDER = 'not-used-by-the-test-provider';

export interface SignInAddress {
  /** ARCH-004 D-2: the host of the custom domain (`ADDRESSES[env].authHost`). */
  readonly host: string;
  /** Its certificate from the edge stack (us-east-1), by cross-region reference. */
  readonly certificate: ICertificate;
  readonly zone: IHostedZone;
  /** The web address's A record: Cognito creates the domain only when the parent name resolves (D-2). */
  readonly after?: IDependable;
  /** The web app's callback address (ARCH-007 D-6): the app's address, `https://<web host>/app/`. */
  readonly webCallbackUrl: string;
  /** The web host's root address, with a slash: the sign-in start page, the sign-out address, is at its top (ARCH-007 D-6). */
  readonly webRootUrl: string;
}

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
  /** Dev stack only: Cognito calls this trigger instead of sending emails (DES-001 §10). Prod sends through SES as Fiare (ARCH-003 D-5). */
  readonly customEmailSender?: CustomEmailSender;
  /**
   * ARCH-004 D-1, D-2: the Apple and Google providers, the sign-in address and OAuth on the two app clients. Without it the
   * pool has none of them (only the stand-alone unit tests of the pool).
   */
  readonly signIn?: SignInAddress;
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
  /** The custom domain, the sign-in address (ARCH-004 D-2). Only with `signIn`. */
  readonly domain?: UserPoolDomain;
  /** The inbound federation trigger that keeps Apple's refresh token (ARCH-004 D-6). Only in a stack with the environment's table. */
  readonly inboundFederation?: InboundFederation;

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
      email: props.environmentName === 'prod' ? UserPoolEmail.withSES(SES_SENDER) : UserPoolEmail.withCognito(),
      ...(props.customEmailSender && { customSenderKmsKey: props.customEmailSender.key }),
      lambdaTriggers: {
        ...(props.preSignUp && { preSignUp: props.preSignUp }),
        ...(props.customEmailSender && { customEmailSender: props.customEmailSender.function }),
      },
    });

    // ARCH-004 D-3, §9: the trigger's calls on this pool only. A separate policy, attached after the pool exists: the pool refers to
    // the function, so the function's role can't refer to the pool.
    if (props.preSignUp?.role) {
      new Policy(this, 'PreSignUpPoolAccess', {
        roles: [props.preSignUp.role],
        statements: [
          new PolicyStatement({ effect: Effect.ALLOW, actions: PRE_SIGN_UP_POOL_ACTIONS, resources: [this.userPool.userPoolArn] }),
        ],
      });
    }

    // ARCH-004 D-6 (SA-4: the wiring belongs in the stack, COMP-11): where the stack has the environment's table, the pool calls the
    // inbound federation trigger. CDK's `lambdaTriggers` has no such trigger, so the L1 property is set here; its version is V1_0.
    const table = environmentTable(this);
    if (table) {
      this.inboundFederation = new InboundFederation(this, 'InboundFederation', { code: backendLambdaCode(this), table });
      this.inboundFederation.function.addPermission('InboundFederationCognito', {
        principal: new ServicePrincipal('cognito-idp.amazonaws.com'),
        sourceArn: this.userPool.userPoolArn,
      });
      (this.userPool.node.defaultChild as CfnUserPool).addPropertyOverride('LambdaConfig.InboundFederation', {
        LambdaArn: this.inboundFederation.function.functionArn,
        LambdaVersion: 'V1_0',
      });
    }

    const signIn = props.signIn;
    let providers: IDependable[] = [];
    // ARCH-004 D-8 (SA-4: the wiring belongs in the stack, COMP-11): the stand-in exists in the dev stack only, as the child
    // `TestProvider`; with it (and `signIn`) the pool adds the OpenID Connect providers `TestApple` and `TestGoogle`.
    const testProvider = signIn ? (Stack.of(this).node.tryFindChild('TestProvider') as TestProvider | undefined) : undefined;
    const testNames = testProvider ? [TEST_APPLE_PROVIDER_NAME, TEST_GOOGLE_PROVIDER_NAME] : [];
    if (signIn) {
      providers = this.addProviders();
      if (testProvider) providers.push(...this.addTestProviders(testProvider.functionUrl.url));
      this.domain = this.addSignInAddress(signIn);
    }
    this.mobileClient = this.addAppClient('MobileClient', `fitness-${props.environmentName}-mobile`, signIn && [MOBILE_CALLBACK_URL], providers, testNames, signIn && [`${signIn.webRootUrl}${SIGN_IN_START_PATH}`]);
    this.webClient = this.addAppClient('WebClient', `fitness-${props.environmentName}-web`, signIn && [signIn.webCallbackUrl], providers, testNames, signIn && [`${signIn.webRootUrl}${SIGN_IN_START_PATH}`]);
  }

  /**
   * ARCH-004 D-2: `Google` (scopes `openid email`) and `SignInWithApple` (scope `email`, no `name`), both mapping `email` and
   * `email_verified`: without the flag Cognito marks the email of an account as unverified at each sign-in. Nothing else is mapped.
   * The keys are dynamic references to the secrets of D-9.
   */
  private addProviders(): IDependable[] {
    const google = new UserPoolIdentityProviderGoogle(this, 'GoogleProvider', {
      userPool: this.userPool,
      clientId: secretField(GOOGLE_SECRET_NAME, 'clientId').unsafeUnwrap(),
      clientSecretValue: secretField(GOOGLE_SECRET_NAME, 'clientSecret'),
      scopes: ['openid', 'email'],
      attributeMapping: { email: ProviderAttribute.GOOGLE_EMAIL, emailVerified: ProviderAttribute.GOOGLE_EMAIL_VERIFIED },
    });
    const apple = new UserPoolIdentityProviderApple(this, 'AppleProvider', {
      userPool: this.userPool,
      clientId: secretField(APPLE_SECRET_NAME, 'servicesId').unsafeUnwrap(),
      teamId: secretField(APPLE_SECRET_NAME, 'teamId').unsafeUnwrap(),
      keyId: secretField(APPLE_SECRET_NAME, 'keyId').unsafeUnwrap(),
      privateKeyValue: secretField(APPLE_SECRET_NAME, 'privateKey'),
      scopes: ['email'],
      attributeMapping: { email: ProviderAttribute.APPLE_EMAIL, emailVerified: ProviderAttribute.APPLE_EMAIL_VERIFIED },
    });
    this.userPool.registerIdentityProvider(google);
    this.userPool.registerIdentityProvider(apple);
    return [google, apple];
  }

  /**
   * ARCH-004 D-8: `TestApple` and `TestGoogle`, OpenID Connect providers that point at the stand-in (`<url>apple`, `<url>google`),
   * with the mapping of D-2 (`email` and `email_verified`; Apple's email is `<id>@privaterelay.example.com` when "Hide my email" is
   * chosen). The secret is a placeholder: the stand-in's access code must never reach Cognito, where
   * DescribeIdentityProvider could read it.
   */
  private addTestProviders(url: string): IDependable[] {
    const make = (id: string, name: string, path: string, attributeMapping: Record<string, ProviderAttribute>) => {
      const provider = new UserPoolIdentityProviderOidc(this, id, {
        userPool: this.userPool,
        name,
        clientId: TEST_PROVIDER_CLIENT_ID,
        clientSecret: TEST_PROVIDER_CLIENT_SECRET_PLACEHOLDER,
        issuerUrl: Fn.join('', [url, path]),
        scopes: ['openid', 'email'],
        attributeRequestMethod: OidcAttributeRequestMethod.GET,
        attributeMapping,
      });
      this.userPool.registerIdentityProvider(provider);
      return provider;
    };
    const mapping = { email: ProviderAttribute.other('email'), emailVerified: ProviderAttribute.other('email_verified') };
    return [
      make('TestAppleProvider', TEST_APPLE_PROVIDER_NAME, 'apple', mapping),
      make('TestGoogleProvider', TEST_GOOGLE_PROVIDER_NAME, 'google', mapping),
    ];
  }

  /**
   * ARCH-004 D-2: the custom domain (classic hosted pages, branding version 1, no prefix domain) with the edge stack's
   * certificate, and its alias A record to the distribution Cognito makes for it. The domain waits for the web address's A record.
   */
  private addSignInAddress(signIn: SignInAddress): UserPoolDomain {
    const domain = this.userPool.addDomain('AuthDomain', {
      customDomain: { domainName: signIn.host, certificate: signIn.certificate },
      managedLoginVersion: ManagedLoginVersion.CLASSIC_HOSTED_UI,
    });
    if (signIn.after) domain.node.addDependency(signIn.after);
    new ARecord(this, 'AuthAliasA', {
      zone: signIn.zone,
      recordName: signIn.host,
      // The domain resource's attribute CloudFrontDistribution (not the deprecated custom resource of UserPoolDomainTarget).
      target: RecordTarget.fromAlias({
        bind: () => ({ hostedZoneId: CloudFrontTarget.getHostedZoneId(this), dnsName: domain.cloudFrontEndpoint }),
      }),
    });
    return domain;
  }

  /**
   * A public app client (no secret) with SRP sign-in, refresh-token revocation (D-11, §3.1). With callback addresses it also has
   * the authorization code grant and only the providers as identity providers (ARCH-004 D-1): no password form on the hosted page.
   */
  private addAppClient(id: string, name: string, callbackUrls: string[] | undefined,
    providers: IDependable[],
    testProviderNames: string[],
    logoutUrls?: string[],
  ): UserPoolClient {
    const client = this.userPool.addClient(id, {
      userPoolClientName: name,
      generateSecret: false,
      authFlows: { userSrp: true },
      preventUserExistenceErrors: true,
      enableTokenRevocation: true,
      // ARCH-007 D-3, CP-007/BR-2: a login ends 30 days after it. Cognito's default, written down so a test can hold it.
      // Token rotation stays off: a refresh gives no new refresh token, so the end doesn't move.
      refreshTokenValidity: Duration.days(30),
      ...(callbackUrls
        ? {
            oAuth: {
              flows: { authorizationCodeGrant: true },
              scopes: [OAuthScope.OPENID, OAuthScope.EMAIL, OAuthScope.COGNITO_ADMIN],
              callbackUrls,
              logoutUrls,
            },
            supportedIdentityProviders: [
              UserPoolClientIdentityProvider.GOOGLE,
              UserPoolClientIdentityProvider.APPLE,
              ...testProviderNames.map((n) => UserPoolClientIdentityProvider.custom(n)),
            ],
          }
        : { disableOAuth: true }),
    });
    // The clients name the providers, so CloudFormation must create the providers first (CDK aws-cognito README).
    for (const provider of providers) client.node.addDependency(provider);
    return client;
  }
}
