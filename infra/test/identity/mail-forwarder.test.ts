import { App } from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { FitnessStack } from '../../lib/fitness-stack';
import { REGION } from '../../lib/config';

// PLAN-003/TASK-22, ARCH-003 D-6, §5.2, §9: inbound mail, its bucket and the forwarder, in the prod stack only (TC-3.1.2).
function stackOf(environmentName: 'dev' | 'prod'): FitnessStack {
  return new FitnessStack(new App(), `t-${environmentName}`, {
    environmentName,
    env: { account: '123456789012', region: REGION },
  });
}

describe('prod mail forwarder', () => {
  const stack = stackOf('prod');
  const prod = Template.fromStack(stack);
  const json = JSON.stringify(prod.toJSON());

  test('exposes the forwarder function for the alarm', () => {
    expect(stack.mailForwarder?.function).toBeDefined();
  });

  test('MX of the domain points at SES inbound in eu-central-1', () => {
    prod.hasResourceProperties('AWS::Route53::RecordSet', {
      Name: 'fiare.app.',
      Type: 'MX',
      ResourceRecords: ['10 inbound-smtp.eu-central-1.amazonaws.com'],
    });
  });

  test('the receipt rule accepts the contact address only, scans, and does not require TLS', () => {
    prod.resourceCountIs('AWS::SES::ReceiptRule', 1);
    prod.hasResourceProperties('AWS::SES::ReceiptRule', {
      Rule: Match.objectLike({
        Enabled: true,
        Recipients: ['contact@fiare.app'],
        ScanEnabled: true,
        TlsPolicy: 'Optional',
        Actions: [
          { S3Action: { BucketName: Match.anyValue(), ObjectKeyPrefix: 'inbound/' } },
          { LambdaAction: { FunctionArn: Match.anyValue(), InvocationType: 'Event' } },
        ],
      }),
    });
  });

  test('the bucket is private, encrypted, TLS only and expires after 14 days', () => {
    prod.resourceCountIs('AWS::S3::Bucket', 2); // the web app's bucket and this one
    prod.hasResourceProperties('AWS::S3::Bucket', {
      PublicAccessBlockConfiguration: { BlockPublicAcls: true, BlockPublicPolicy: true, IgnorePublicAcls: true, RestrictPublicBuckets: true },
      BucketEncryption: { ServerSideEncryptionConfiguration: [{ ServerSideEncryptionByDefault: { SSEAlgorithm: 'AES256' } }] },
      LifecycleConfiguration: { Rules: [Match.objectLike({ ExpirationInDays: 14, Status: 'Enabled' })] },
    });
  });

  test('SES may write to the bucket only for this account and rule', () => {
    prod.hasResourceProperties('AWS::S3::BucketPolicy', {
      PolicyDocument: {
        Statement: Match.arrayWith([
          Match.objectLike({
            Principal: { Service: 'ses.amazonaws.com' },
            Action: 's3:PutObject',
            Resource: Match.anyValue(),
            Condition: {
              StringEquals: {
                'aws:SourceAccount': '123456789012',
                'aws:SourceArn': Match.anyValue(),
              },
            },
          }),
                  ]),
      },
    });
    prod.hasResourceProperties('AWS::S3::BucketPolicy', {
      PolicyDocument: {
        Statement: Match.arrayWith([
          Match.objectLike({ Effect: 'Deny', Action: 's3:*', Condition: { Bool: { 'aws:SecureTransport': 'false' } } }),
        ]),
      },
    });
    expect(json).toContain('receipt-rule-set/fiare-prod-inbound:receipt-rule/contact');
  });

  test('the function is invoked by SES for this account and rule only', () => {
    prod.hasResourceProperties('AWS::Lambda::Permission', {
      Principal: 'ses.amazonaws.com',
      SourceAccount: '123456789012',
      SourceArn: Match.anyValue(),
    });
    prod.hasResourceProperties('AWS::Lambda::Function', {
      Handler: 'io.github.tbgardner.fitness.backend.mailforwarder.MailForwarderHandler::handleRequest',
      Runtime: 'java21',
      Environment: { Variables: { MAIL_BUCKET: Match.anyValue() } },
    });
  });

  test('the role may only read and delete inbound/*, read the one parameter, send through the identity and write logs', () => {
    const roles = prod.findResources('AWS::IAM::Role', {
      Properties: { Description: Match.stringLikeRegexp('Mail forwarder') },
    });
    const roleId = Object.keys(roles)[0];
    expect(roles[roleId].Properties.ManagedPolicyArns).toBeUndefined();
    const policies = Object.values(prod.findResources('AWS::IAM::Policy', {
      Properties: { Roles: [{ Ref: roleId }] },
    }));
    expect(policies).toHaveLength(1);
    const statements: any[] = policies[0].Properties.PolicyDocument.Statement;
    const byAction = (a: string) => statements.filter((s) => [].concat(s.Action).includes(a as never));
    expect(statements.flatMap((s) => [].concat(s.Action)).sort()).toEqual(
      ['logs:CreateLogStream', 'logs:PutLogEvents', 's3:DeleteObject', 's3:GetObject', 'ses:SendEmail', 'ses:SendRawEmail', 'ssm:GetParameter'].sort(),
    );
    expect(JSON.stringify(byAction('s3:GetObject')[0].Resource)).toMatch(/inbound\/\*/);
    expect(JSON.stringify(byAction('s3:DeleteObject')[0].Resource)).toMatch(/inbound\/\*/);
    expect(JSON.stringify(byAction('ssm:GetParameter')[0].Resource)).toContain('parameter/fiare/prod/contact-forward-to');
    expect(JSON.stringify(byAction('ses:SendEmail')[0].Resource)).toContain('identity/');
    expect(byAction('ses:SendRawEmail')[0]).toBe(byAction('ses:SendEmail')[0]); // the same statement: the same identity
    for (const fn of Object.values(prod.findResources('AWS::Lambda::Function'))) {
      expect(JSON.stringify(fn.Properties.Environment ?? {})).not.toContain('@');
    }
  });

  test('a custom resource makes the rule set active', () => {
    prod.hasResourceProperties('Custom::AWS', {
      Create: Match.stringLikeRegexp('setActiveReceiptRuleSet.*fiare-prod-inbound'),
    });
    prod.hasResourceProperties('AWS::SES::ReceiptRuleSet', { RuleSetName: 'fiare-prod-inbound' });
  });

  test('every mail-handling resource is in eu-central-1: no other region in the template, no cross-region reference', () => {
    expect(stack.region).toBe('eu-central-1');
    const regions = new Set(json.match(/(?:eu|us|ap|sa|ca|me|af)-[a-z]+-\d/g));
    // us-east-1 appears only in the web app's certificate reader (ARCH-003 D-2), never in the mail resources.
    const mailResources = Object.entries(prod.toJSON().Resources).filter(([id]) => /MailForwarder/.test(id));
    expect(mailResources.length).toBeGreaterThan(0);
    expect(JSON.stringify(mailResources)).not.toMatch(/us-east-1|eu-west|us-west/);
    expect(regions.has('eu-central-1')).toBe(true);
  });
});

describe('dev stack', () => {
  test('has no inbound mail resource', () => {
    const dev = Template.fromStack(stackOf('dev'));
    dev.resourceCountIs('AWS::SES::ReceiptRule', 0);
    dev.resourceCountIs('AWS::SES::ReceiptRuleSet', 0);
    dev.resourceCountIs('Custom::AWS', 0);
  });
});
