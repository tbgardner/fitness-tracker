import { App } from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { ADDRESSES, EDGE_REGION, ENVIRONMENTS, HOSTED_ZONE_ID } from '../../lib/config';
import { EdgeStack } from '../../lib/domain/edge-stack';

// PLAN-003/TASK-12, ARCH-003 D-1 and D-2: the edge stacks hold the CloudFront certificate and its validation records only.
describe.each(ENVIRONMENTS)('edge stack of %s', (environmentName) => {
  const stack = new EdgeStack(new App(), `fitness-${environmentName}-edge`, {
    environmentName,
    env: { account: '111111111111', region: EDGE_REGION },
  });
  const template = Template.fromStack(stack);
  const { webHost, redirectHosts, authHost } = ADDRESSES[environmentName];

  test('is in us-east-1', () => {
    expect(stack.region).toBe('us-east-1');
  });

  test('has two certificates: the web host\'s and the sign-in address\'s', () => {
    template.resourceCountIs('AWS::CertificateManager::Certificate', 2);
  });

  test('has a DNS-validated certificate for the sign-in address, with authHost as its main name (ARCH-004 D-2)', () => {
    template.hasResourceProperties('AWS::CertificateManager::Certificate', {
      DomainName: authHost,
      ValidationMethod: 'DNS',
      DomainValidationOptions: [Match.objectLike({ DomainName: authHost, HostedZoneId: HOSTED_ZONE_ID })],
    });
    expect(stack.authCertificate).toBeDefined();
  });

  test('has an unchanged DNS-validated certificate for the web host (and the redirect hosts)', () => {
    template.hasResourceProperties('AWS::CertificateManager::Certificate', {
      DomainName: webHost,
      ValidationMethod: 'DNS',
      DomainValidationOptions: Match.arrayWith([
        Match.objectLike({ DomainName: webHost, HostedZoneId: HOSTED_ZONE_ID }),
      ]),
      ...(redirectHosts.length > 0 ? { SubjectAlternativeNames: [...redirectHosts] } : {}),
    });
  });

  test('refers to the hosted zone and does not create one', () => {
    template.resourceCountIs('AWS::Route53::HostedZone', 0);
  });

  test('has no record of its own (the validation records are the certificate\'s)', () => {
    template.resourceCountIs('AWS::Route53::RecordSet', 0);
  });

  test('holds no data store', () => {
    for (const type of ['AWS::DynamoDB::Table', 'AWS::S3::Bucket', 'AWS::Cognito::UserPool', 'AWS::RDS::DBInstance']) {
      template.resourceCountIs(type, 0);
    }
  });
});

test('dev certificate is for dev.fiare.app only; prod has fiare.app with www.fiare.app', () => {
  expect(ADDRESSES.dev.webHost).toBe('dev.fiare.app');
  expect(ADDRESSES.dev.redirectHosts).toEqual([]);
  expect(ADDRESSES.prod.webHost).toBe('fiare.app');
  expect(ADDRESSES.prod.redirectHosts).toEqual(['www.fiare.app']);
  expect(ADDRESSES.dev.authHost).toBe('auth.dev.fiare.app');
  expect(ADDRESSES.prod.authHost).toBe('auth.fiare.app');
});
