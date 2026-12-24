import { App } from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { FitnessStack } from '../../lib/fitness-stack';
import { REGION } from '../../lib/config';

// PLAN-003/TASK-20, ARCH-003 D-7: the SES identity and the sender authentication records, in the prod stack only.
function templateOf(environmentName: 'dev' | 'prod'): Template {
  const stack = new FitnessStack(new App(), `t-${environmentName}`, {
    environmentName,
    env: { account: '123456789012', region: REGION },
  });
  return Template.fromStack(stack);
}

describe('prod sender identity', () => {
  const prod = templateOf('prod');

  test('the domain identity uses Easy DKIM with 2048-bit keys and the custom MAIL FROM', () => {
    prod.resourceCountIs('AWS::SES::EmailIdentity', 1);
    prod.hasResourceProperties('AWS::SES::EmailIdentity', {
      EmailIdentity: 'fiare.app',
      DkimAttributes: { SigningEnabled: true },
      DkimSigningAttributes: { NextSigningKeyLength: 'RSA_2048_BIT' },
      MailFromAttributes: { MailFromDomain: 'mail.fiare.app' },
    });
  });

  test('three DKIM CNAME records', () => {
    const cnames = prod.findResources('AWS::Route53::RecordSet', { Properties: { Type: 'CNAME' } });
    expect(Object.keys(cnames)).toHaveLength(3);
    for (const r of Object.values(cnames)) {
      expect(r.Properties.HostedZoneId).toBe('Z0201235390AF9R4VVTL5');
      expect(JSON.stringify(r.Properties.Name)).toContain('DkimDNSTokenName');
      expect(JSON.stringify(r.Properties.ResourceRecords)).toContain('DkimDNSTokenValue');
    }
  });

  test('MAIL FROM MX and SPF records', () => {
    prod.hasResourceProperties('AWS::Route53::RecordSet', {
      Name: 'mail.fiare.app.',
      Type: 'MX',
      ResourceRecords: ['10 feedback-smtp.eu-central-1.amazonses.com'],
    });
    prod.hasResourceProperties('AWS::Route53::RecordSet', {
      Name: 'mail.fiare.app.',
      Type: 'TXT',
      ResourceRecords: ['"v=spf1 include:amazonses.com -all"'],
    });
  });

  test('SPF on the bare domain', () => {
    prod.hasResourceProperties('AWS::Route53::RecordSet', {
      Name: 'fiare.app.',
      Type: 'TXT',
      ResourceRecords: ['"v=spf1 -all"'],
    });
  });

  test('DMARC with p=quarantine and no report address', () => {
    prod.hasResourceProperties('AWS::Route53::RecordSet', {
      Name: '_dmarc.fiare.app.',
      Type: 'TXT',
      ResourceRecords: ['"v=DMARC1; p=quarantine"'],
    });
    expect(JSON.stringify(prod.toJSON())).not.toMatch(/rua=|ruf=/);
  });

  // PLAN-003/TASK-26 (ARCH-003 D-5) replaced Cognito's built-in sender with SES.
  test('the Cognito sender is SES', () => {
    prod.hasResourceProperties('AWS::Cognito::UserPool', { EmailConfiguration: { EmailSendingAccount: 'DEVELOPER' } });
  });
});

describe('dev stack', () => {
  test('has no mail resource', () => {
    const dev = templateOf('dev');
    dev.resourceCountIs('AWS::SES::EmailIdentity', 0);
    const txt = dev.findResources('AWS::Route53::RecordSet', { Properties: { Type: Match.anyValue() } });
    const types = Object.values(txt).map((r) => r.Properties.Type);
    expect(types).not.toContain('MX');
    expect(types).not.toContain('TXT');
    expect(types).not.toContain('CNAME');
  });
});
