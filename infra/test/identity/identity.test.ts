import { App } from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { HttpUrlIntegration } from 'aws-cdk-lib/aws-apigatewayv2-integrations';
import { buildApp } from '../../bin/fitness';
import { FitnessStack } from '../../lib/fitness-stack';

// PLAN-001/TASK-9: the Cognito user pool and app clients (COMP-4, COMP-9, DES-001 D-7, §3.1), the HTTP API in both stacks
// (Q-TASK-3-1, Q-TASK-3-2) and the dev code catcher, dev stack only (DES-001 §9, §10).
const ENVIRONMENTS = ['dev', 'prod'] as const;

function stack(env: string, app: App = buildApp(new App())): FitnessStack {
  return app.node.findChild(`fitness-${env}`) as FitnessStack;
}

function logicalId(s: FitnessStack, construct: { node: { defaultChild?: unknown } }): string {
  return s.getLogicalId(construct.node.defaultChild as never);
}

function ref(s: FitnessStack, construct: { node: { defaultChild?: unknown } }): { Ref: string } {
  return { Ref: logicalId(s, construct) };
}

function arn(s: FitnessStack, construct: { node: { defaultChild?: unknown } }): { 'Fn::GetAtt': string[] } {
  return { 'Fn::GetAtt': [logicalId(s, construct), 'Arn'] };
}

describe.each(ENVIRONMENTS)('%s user pool (D-7)', (env) => {
  const s = stack(env);
  const template = Template.fromStack(s);

  test('one user pool, email as username, self sign-up, email verified by code, Cognito built-in email', () => {
    template.resourceCountIs('AWS::Cognito::UserPool', 1);
    template.hasResourceProperties('AWS::Cognito::UserPool', {
      UserPoolName: `fitness-${env}`,
      UsernameAttributes: ['email'],
      AliasAttributes: Match.absent(),
      AutoVerifiedAttributes: ['email'],
      AdminCreateUserConfig: { AllowAdminCreateUserOnly: false },
      VerificationMessageTemplate: { DefaultEmailOption: 'CONFIRM_WITH_CODE' },
      EmailConfiguration: env === 'prod' ? { EmailSendingAccount: 'DEVELOPER' } : { EmailSendingAccount: 'COGNITO_DEFAULT' },
      UsernameConfiguration: { CaseSensitive: false },
    });
  });

  // FLC-045: the Lite plan, so the dev pool's test sign-ups cost $0.0055 per monthly active user past the free tier, not $0.015.
  test('the user pool is on the Lite feature plan', () => {
    template.hasResourceProperties('AWS::Cognito::UserPool', { UserPoolTier: 'LITE' });
  });

  // PLAN-002/TASK-16, DES-002 D-9: Cognito has one message template for sign-up, new-code and reset codes, so one subject covers
  // TC-9.3.1, TC-9.3.2 and TC-9.3.3. The dev stack sends no email (DES-001 §10), so the subject is checked on the pool.
  test('TC-9.3.1, TC-9.3.2, TC-9.3.3: the one verification template has the subject "Verify your new Fiare account"', () => {
    const pools = Object.values(template.findResources('AWS::Cognito::UserPool')) as { Properties: Record<string, any> }[];
    expect(pools).toHaveLength(1);
    const props = pools[0].Properties;
    expect(props.VerificationMessageTemplate.EmailSubject).toBe('Verify your new Fiare account');
    expect(props.EmailVerificationSubject).toBe('Verify your new Fiare account');
    expect(props.VerificationMessageTemplate.EmailSubject).not.toContain('Fitness tracker');
    // No second template for reset or new codes (DES-002 §13).
    expect(props.VerificationMessageTemplate.EmailSubjectByLink).toBeUndefined();
    expect(props.AdminCreateUserConfig.InviteMessageTemplate).toBeUndefined();
  });

  // TC-9.5.1, TC-9.5.2, TC-9.5.3: the email as it was before this Brief, with only the subject changed.
  test('TC-9.5.1, TC-9.5.2, TC-9.5.3: only the subject differs from the email of SPEC-001: same body, same built-in sender', () => {
    template.hasResourceProperties('AWS::Cognito::UserPool', {
      VerificationMessageTemplate: {
        DefaultEmailOption: 'CONFIRM_WITH_CODE',
        EmailMessage: 'The verification code to your new account is {####}',
        EmailSubject: 'Verify your new Fiare account',
        SmsMessage: 'The verification code to your new account is {####}',
      },
      EmailVerificationMessage: 'The verification code to your new account is {####}',
    });
    const props = (Object.values(template.findResources('AWS::Cognito::UserPool'))[0] as { Properties: Record<string, any> }).Properties;
    expect(props.EmailConfiguration.ReplyToEmailAddress).toBeUndefined();
  });

  // ARCH-003 D-5: TC-4.1.1, TC-4.1.2, TC-4.2.1 are confirmed after the deploy (TASK-31); this is the assertion of D-5.
  test('D-5: prod sends through SES as "Fiare" <no-reply@fiare.app> in eu-central-1; dev has none of it', () => {
    const props = (Object.values(template.findResources('AWS::Cognito::UserPool'))[0] as { Properties: Record<string, any> }).Properties;
    if (env === 'prod') {
      expect(props.EmailConfiguration.EmailSendingAccount).toBe('DEVELOPER');
      expect(props.EmailConfiguration.From).toBe('Fiare <no-reply@fiare.app>');
      expect(props.EmailConfiguration.SourceArn).toEqual({
        'Fn::Join': ['', ['arn:', { Ref: 'AWS::Partition' }, ':ses:eu-central-1:', { Ref: 'AWS::AccountId' }, ':identity/fiare.app']],
      });
    } else {
      expect(props.EmailConfiguration.EmailSendingAccount).toBe('COGNITO_DEFAULT');
      expect(props.EmailConfiguration.From).toBeUndefined();
      expect(props.EmailConfiguration.SourceArn).toBeUndefined();
    }
  });

  test('password policy: at least 8 characters with a digit (SPEC-001/US-1.AC-4)', () => {
    template.hasResourceProperties('AWS::Cognito::UserPool', {
      Policies: {
        PasswordPolicy: {
          MinimumLength: 8,
          RequireNumbers: true,
          RequireLowercase: false,
          RequireUppercase: false,
          RequireSymbols: false,
        },
      },
    });
  });

  test('custom attribute for the accepted privacy-notice version', () => {
    template.hasResourceProperties('AWS::Cognito::UserPool', {
      Schema: Match.arrayWith([
        Match.objectLike({ Name: 'email', Required: true }),
        Match.objectLike({ Name: 'privacy_version', AttributeDataType: 'String', Mutable: true }),
      ]),
    });
  });

  test('password reset by email code only', () => {
    template.hasResourceProperties('AWS::Cognito::UserPool', {
      AccountRecoverySetting: { RecoveryMechanisms: [{ Name: 'verified_email', Priority: 1 }] },
    });
  });

  test('two public app clients, mobile and web: SRP, prevent user existence errors, token revocation (OAuth: see social-sign-in.test.ts)', () => {
    template.resourceCountIs('AWS::Cognito::UserPoolClient', 2);
    for (const client of ['mobile', 'web']) {
      template.hasResourceProperties('AWS::Cognito::UserPoolClient', {
        ClientName: `fitness-${env}-${client}`,
        UserPoolId: ref(s, s.identity.userPool),
        GenerateSecret: false,
        ExplicitAuthFlows: ['ALLOW_USER_SRP_AUTH', 'ALLOW_REFRESH_TOKEN_AUTH'],
        PreventUserExistenceErrors: 'ENABLED',
        EnableTokenRevocation: true,
      });
    }
  });

  // PLAN-007/TASK-10, ARCH-007 D-3, CP-007/BR-2: the refresh token lasts 30 days (43200 minutes); rotation stays off.
  test('D-3: both app clients hold the refresh token for 30 days, with no token rotation', () => {
    const clients = Object.values(template.findResources('AWS::Cognito::UserPoolClient')) as { Properties: Record<string, any> }[];
    expect(clients).toHaveLength(2);
    for (const client of clients) {
      expect(client.Properties.RefreshTokenValidity).toBe(43200);
      expect(client.Properties.TokenValidityUnits).toEqual({ RefreshToken: 'minutes' });
      expect(client.Properties.RefreshTokenRotation).toBeUndefined();
    }
  });

  test('the pool id and the client ids are stack outputs', () => {
    template.hasOutput('UserPoolId', { Value: ref(s, s.identity.userPool) });
    template.hasOutput('MobileAppClientId', { Value: ref(s, s.identity.mobileClient) });
    template.hasOutput('WebAppClientId', { Value: ref(s, s.identity.webClient) });
  });
});

describe.each(ENVIRONMENTS)('%s HTTP API', (env) => {
  test('FitnessHttpApi with a JWT authorizer whose issuer is this pool and whose audiences are the mobile and web app clients', () => {
    const s = stack(env);
    // The authorizer resource is created with the first route (TASK-29 adds the real ones); add one to see it.
    s.httpApi.api.addRoutes({ path: '/probe', integration: new HttpUrlIntegration('Probe', 'https://example.com') });
    const template = Template.fromStack(s);

    template.resourceCountIs('AWS::ApiGatewayV2::Api', 1);
    template.resourceCountIs('AWS::ApiGatewayV2::Authorizer', 1);
    template.hasResourceProperties('AWS::ApiGatewayV2::Authorizer', {
      AuthorizerType: 'JWT',
      IdentitySource: ['$request.header.Authorization'],
      JwtConfiguration: {
        Audience: [ref(s, s.identity.mobileClient), ref(s, s.identity.webClient)],
        Issuer: { 'Fn::Join': ['', ['https://cognito-idp.eu-central-1.amazonaws.com/', ref(s, s.identity.userPool)]] },
      },
    });
    template.hasResourceProperties('AWS::ApiGatewayV2::Route', { AuthorizationType: 'JWT' });
  });
});

describe('dev code catcher (DES-001 §9, §10)', () => {
  const dev = stack('dev');
  const prod = stack('prod');
  const devTemplate = Template.fromStack(dev);
  const prodTemplate = Template.fromStack(prod);
  const catcher = dev.codeCatcher!;

  test('the prod stack has no custom email-sender trigger, no code table and no code KMS key', () => {
    expect(prod.codeCatcher).toBeUndefined();
    // No code catcher function (other functions, e.g. TASK-29's ApiFunction, may exist).
    expect(
      Object.values(prodTemplate.findResources('AWS::Lambda::Function')).filter((f) =>
        String(f.Properties.Handler).includes('.codecatcher.'),
      ),
    ).toEqual([]);
    prodTemplate.resourceCountIs('AWS::KMS::Key', 0);
    prodTemplate.resourceCountIs('AWS::DynamoDB::Table', 0);
    prodTemplate.resourceCountIs('AWS::DynamoDB::GlobalTable', 1);
    prodTemplate.hasResourceProperties('AWS::DynamoDB::GlobalTable', { TableName: 'fitness-prod' });
    prodTemplate.hasResourceProperties('AWS::Cognito::UserPool', {
      LambdaConfig: Match.objectLike({ CustomEmailSender: Match.absent(), KMSKeyID: Match.absent() }),
    });
  });

  test('the dev stack has all three: the trigger, the code table and the code KMS key', () => {
    // Exactly one code catcher function (other functions, e.g. TASK-29's ApiFunction, may exist).
    expect(
      Object.values(devTemplate.findResources('AWS::Lambda::Function')).filter((f) =>
        String(f.Properties.Handler).includes('.codecatcher.'),
      ),
    ).toHaveLength(1);
    devTemplate.resourceCountIs('AWS::KMS::Key', 1);
    devTemplate.resourceCountIs('AWS::DynamoDB::Table', 1);
    devTemplate.hasResourceProperties('AWS::DynamoDB::Table', { TableName: 'fitness-test-codes-dev' });
  });

  test('the dev pool calls the trigger instead of sending emails, with the code KMS key', () => {
    devTemplate.hasResourceProperties('AWS::Cognito::UserPool', {
      LambdaConfig: {
        CustomEmailSender: { LambdaArn: arn(dev, catcher.function), LambdaVersion: 'V1_0' },
        KMSKeyID: arn(dev, catcher.key),
      },
    });
    devTemplate.hasResourceProperties('AWS::Lambda::Permission', {
      Action: 'lambda:InvokeFunction',
      Principal: 'cognito-idp.amazonaws.com',
      SourceArn: arn(dev, dev.identity.userPool),
    });
  });

  test('the trigger is a Java 21 Lambda from the backend module, package codecatcher, with its own log group', () => {
    devTemplate.hasResourceProperties('AWS::Lambda::Function', {
      Runtime: 'java21',
      Handler: 'io.github.tbgardner.fitness.backend.codecatcher.CodeCatcherHandler::handleRequest',
      Role: arn(dev, catcher.role),
      Environment: { Variables: { CODE_TABLE_NAME: ref(dev, catcher.table), CODE_KEY_ARN: arn(dev, catcher.key) } },
      LoggingConfig: { LogGroup: ref(dev, catcher.logGroup) },
    });
    devTemplate.hasResourceProperties('AWS::Logs::LogGroup', { RetentionInDays: 14 });
  });

  test('a symmetric customer managed KMS key that Cognito may encrypt with', () => {
    devTemplate.hasResourceProperties('AWS::KMS::Key', {
      KeySpec: Match.absent(), // SYMMETRIC_DEFAULT
      KeyUsage: Match.absent(), // ENCRYPT_DECRYPT
      KeyPolicy: {
        Statement: Match.arrayWith([
          Match.objectLike({
            Effect: 'Allow',
            Principal: { Service: 'cognito-idp.amazonaws.com' },
            Action: 'kms:Encrypt',
            Condition: Match.objectLike({ StringEquals: { 'aws:SourceAccount': { Ref: 'AWS::AccountId' } } }),
          }),
        ]),
      },
    });
  });

  test('the table fitness-test-codes-dev: on-demand, PK/SK, TTL on expiresAt, removal policy DESTROY', () => {
    devTemplate.hasResource('AWS::DynamoDB::Table', {
      DeletionPolicy: 'Delete',
      UpdateReplacePolicy: 'Delete',
      Properties: {
        TableName: 'fitness-test-codes-dev',
        BillingMode: 'PAY_PER_REQUEST',
        KeySchema: [
          { AttributeName: 'PK', KeyType: 'HASH' },
          { AttributeName: 'SK', KeyType: 'RANGE' },
        ],
        TimeToLiveSpecification: { AttributeName: 'expiresAt', Enabled: true },
      },
    });
  });

  test("the trigger's role may only write to the table (PutItem, UpdateItem for FLC-047), decrypt with the code key and write its own logs", () => {
    const roleId = logicalId(dev, catcher.role);
    const role = devTemplate.findResources('AWS::IAM::Role')[roleId];
    expect(role.Properties.AssumeRolePolicyDocument.Statement).toEqual([
      { Action: 'sts:AssumeRole', Effect: 'Allow', Principal: { Service: 'lambda.amazonaws.com' } },
    ]);
    expect(role.Properties.ManagedPolicyArns).toBeUndefined();
    expect(role.Properties.Policies).toBeUndefined();

    const policies = Object.values(devTemplate.findResources('AWS::IAM::Policy')).filter((p) =>
      JSON.stringify(p.Properties.Roles).includes(roleId),
    );
    expect(policies).toHaveLength(1);
    expect(policies[0].Properties.Roles).toEqual([{ Ref: roleId }]);

    type Statement = { Action: string | string[]; Effect: string; Resource: unknown };
    const statements: Statement[] = policies[0].Properties.PolicyDocument.Statement;
    const actions = (s: Statement) => [s.Action].flat().sort();
    expect(statements.map(actions)).toEqual([
      ['dynamodb:PutItem', 'dynamodb:UpdateItem'],
      ['kms:Decrypt'],
      ['logs:CreateLogStream', 'logs:PutLogEvents'],
    ]);
    expect(statements.map((s) => s.Effect)).toEqual(['Allow', 'Allow', 'Allow']);
    expect(statements.map((s) => s.Resource)).toEqual([[arn(dev, catcher.table)], arn(dev, catcher.key), arn(dev, catcher.logGroup)]);
  });
});

// PLAN-001/TASK-59: the pre-sign-up trigger, in both stacks (DES-001 D-7, §8 NFR-3).
describe.each(ENVIRONMENTS)('%s pre-sign-up trigger (D-7)', (env) => {
  const s = stack(env);
  const template = Template.fromStack(s);

  test('the user pool calls the trigger, a Java 21 Lambda from the backend module, package presignup', () => {
    template.hasResourceProperties('AWS::Cognito::UserPool', {
      LambdaConfig: Match.objectLike({ PreSignUp: arn(s, s.preSignUp.function) }),
    });
    template.hasResourceProperties('AWS::Lambda::Function', {
      Runtime: 'java21',
      Handler: 'io.github.tbgardner.fitness.backend.presignup.PreSignUpHandler::handleRequest',
      Role: arn(s, s.preSignUp.role),
    });
    template.hasResourceProperties('AWS::Lambda::Permission', {
      Action: 'lambda:InvokeFunction',
      FunctionName: arn(s, s.preSignUp.function),
      Principal: 'cognito-idp.amazonaws.com',
      SourceArn: arn(s, s.identity.userPool),
    });
  });

  test("its role has its logs and, on its stack's pool only, the three calls of D-3", () => {
    const roleId = logicalId(s, s.preSignUp.role);
    const role = template.findResources('AWS::IAM::Role')[roleId];
    expect(role.Properties.ManagedPolicyArns).toBeUndefined();
    expect(role.Properties.Policies).toBeUndefined();
    const policies = Object.values(template.findResources('AWS::IAM::Policy')).filter((p) =>
      JSON.stringify(p.Properties.Roles).includes(roleId),
    );
    // The logs policy, and the separate pool policy (the pool refers to the function, so the role can't refer to the pool).
    expect(policies).toHaveLength(2);
    type Statement = { Action: string | string[]; Effect: string; Resource: unknown };
    const statements: Statement[] = policies.flatMap((p) => p.Properties.PolicyDocument.Statement);
    // Logs, the token delete (below) and the pool calls.
    expect(statements).toHaveLength(3);
    const logs = statements.find((x) => [x.Action].flat().includes('logs:PutLogEvents'))!;
    expect([logs.Action].flat().sort()).toEqual(['logs:CreateLogStream', 'logs:PutLogEvents']);
    expect(logs.Resource).toEqual(arn(s, s.preSignUp.logGroup));
    const pool = statements.find((x) => [x.Action].flat().includes('cognito-idp:ListUsers'))!;
    expect([pool.Action].flat().sort()).toEqual([
      'cognito-idp:AdminDeleteUser',
      'cognito-idp:AdminLinkProviderForUser',
      'cognito-idp:ListUsers',
    ]);
    expect(pool.Effect).toBe('Allow');
    expect(pool.Resource).toEqual(arn(s, s.identity.userPool));
  });
});

// PLAN-004/TASK-29: Apple's refresh token (ARCH-004 D-6, AP-8, §9): the inbound federation trigger puts it, the pre-sign-up trigger
// deletes it when it refuses the sign-in; both only on the leading key APPLETOKEN#*.
describe.each(ENVIRONMENTS)('%s inbound federation trigger (ARCH-004 D-6)', (env) => {
  const s = stack(env);
  const template = Template.fromStack(s);
  type Statement = { Action: string | string[]; Effect: string; Resource: unknown; Condition?: unknown };
  const statementsOf = (role: { node: { id: string } }): Statement[] => {
    const roleId = logicalId(s, role as never);
    return Object.values(template.findResources('AWS::IAM::Policy'))
      .filter((p) => JSON.stringify(p.Properties.Roles).includes(roleId))
      .flatMap((p) => p.Properties.PolicyDocument.Statement);
  };
  const tableArn = { 'Fn::GetAtt': [logicalId(s, s.table.table), 'Arn'] };
  const onlyAppleTokens = { 'ForAllValues:StringLike': { 'dynamodb:LeadingKeys': ['APPLETOKEN#*'] } };

  test('the pool calls the trigger, version V1_0, a Java 21 Lambda of package federation that Cognito may invoke', () => {
    const inbound = s.identity.inboundFederation!;
    template.hasResourceProperties('AWS::Cognito::UserPool', {
      LambdaConfig: Match.objectLike({ InboundFederation: { LambdaArn: arn(s, inbound.function), LambdaVersion: 'V1_0' } }),
    });
    template.hasResourceProperties('AWS::Lambda::Function', {
      Runtime: 'java21',
      Handler: 'io.github.tbgardner.fitness.backend.federation.InboundFederationHandler::handleRequest',
      Role: arn(s, inbound.role),
      Environment: { Variables: { TABLE_NAME: { Ref: logicalId(s, s.table.table) } } },
    });
    template.hasResourceProperties('AWS::Lambda::Permission', {
      Action: 'lambda:InvokeFunction',
      FunctionName: arn(s, inbound.function),
      Principal: 'cognito-idp.amazonaws.com',
      SourceArn: arn(s, s.identity.userPool),
    });
  });

  test('its role has its logs and PutItem on the leading key APPLETOKEN#* only', () => {
    const statements = statementsOf(s.identity.inboundFederation!.role);
    expect(statements).toHaveLength(2);
    const put = statements.find((x) => [x.Action].flat().includes('dynamodb:PutItem'))!;
    expect(put).toEqual({ Action: 'dynamodb:PutItem', Effect: 'Allow', Resource: tableArn, Condition: onlyAppleTokens });
    expect(statements.filter((x) => x !== put).map((x) => [x.Action].flat().sort())).toEqual([['logs:CreateLogStream', 'logs:PutLogEvents']]);
  });

  test('the pre-sign-up trigger has the table name and DeleteItem on the leading key APPLETOKEN#* only', () => {
    template.hasResourceProperties('AWS::Lambda::Function', {
      Handler: 'io.github.tbgardner.fitness.backend.presignup.PreSignUpHandler::handleRequest',
      Environment: Match.objectLike({ Variables: Match.objectLike({ TABLE_NAME: { Ref: logicalId(s, s.table.table) } }) }),
    });
    const deletes = statementsOf(s.preSignUp.role).filter((x) => [x.Action].flat().some((a) => a.startsWith('dynamodb:')));
    expect(deletes).toEqual([{ Action: 'dynamodb:DeleteItem', Effect: 'Allow', Resource: tableArn, Condition: onlyAppleTokens }]);
  });
});
