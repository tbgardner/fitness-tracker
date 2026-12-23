import { App } from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { ADDRESSES, EDGE_REGION, HOSTED_ZONE_ID, REGION } from '../../lib/config';
import { EdgeStack } from '../../lib/domain/edge-stack';
import { FitnessStack } from '../../lib/fitness-stack';
import { buildApp } from '../../bin/fitness';

// PLAN-003/TASK-14 and TASK-17, ARCH-003 D-4 and §3.1: each API is served at its own host (CP-003/US-5.AC-2, US-7.AC-1, BR-1).
describe.each(['dev', 'prod'] as const)('%s API address', (environmentName) => {
  const app = new App();
  const env = { account: '111111111111' };
  const edge = new EdgeStack(app, `fitness-${environmentName}-edge`, { environmentName, env: { ...env, region: EDGE_REGION } });
  const stack = new FitnessStack(app, `fitness-${environmentName}`, {
    environmentName,
    env: { ...env, region: REGION },
    crossRegionReferences: true,
    webCertificate: edge.certificate,
  });
  const template = Template.fromStack(stack);
  const host = ADDRESSES[environmentName].apiHost;

  test('the API has a custom domain name with a regional TLS 1.2 certificate', () => {
    template.hasResourceProperties('AWS::ApiGatewayV2::DomainName', {
      DomainName: host,
      DomainNameConfigurations: [
        Match.objectLike({ EndpointType: 'REGIONAL', SecurityPolicy: 'TLS_1_2', CertificateArn: Match.anyValue() }),
      ],
    });
  });

  test('the certificate is for the API host and DNS-validated in the domain hosted zone', () => {
    template.hasResourceProperties('AWS::CertificateManager::Certificate', {
      DomainName: host,
      ValidationMethod: 'DNS',
      DomainValidationOptions: [Match.objectLike({ DomainName: host, HostedZoneId: HOSTED_ZONE_ID })],
    });
  });

  test('the $default stage is mapped to the domain', () => {
    template.resourceCountIs('AWS::ApiGatewayV2::ApiMapping', 1);
    template.hasResourceProperties('AWS::ApiGatewayV2::ApiMapping', {
      ApiId: Match.anyValue(),
      DomainName: Match.anyValue(),
      Stage: Match.anyValue(),
    });
  });

  test('A and AAAA alias records point the API host at the domain name', () => {
    for (const type of ['A', 'AAAA']) {
      template.hasResourceProperties('AWS::Route53::RecordSet', {
        Name: `${host}.`,
        Type: type,
        HostedZoneId: HOSTED_ZONE_ID,
        AliasTarget: Match.objectLike({ DNSName: Match.anyValue(), HostedZoneId: Match.anyValue() }),
      });
    }
  });

  test('the execute-api endpoint is disabled', () => {
    template.hasResourceProperties('AWS::ApiGatewayV2::Api', { DisableExecuteApiEndpoint: true });
  });

  test('CORS allows one origin: the web address of the same environment', () => {
    template.hasResourceProperties('AWS::ApiGatewayV2::Api', {
      CorsConfiguration: Match.objectLike({ AllowOrigins: [`https://${ADDRESSES[environmentName].webHost}`] }),
    });
  });

  test('ApiUrl is the API address', () => {
    template.hasOutput('ApiUrl', { Value: `https://${host}` });
  });
});

test('the app builds both environments with the API domain', () => {
  const built = buildApp(new App());
  for (const name of ['dev', 'prod']) {
    const t = Template.fromStack(built.node.findChild(`fitness-${name}`) as FitnessStack);
    t.resourceCountIs('AWS::ApiGatewayV2::DomainName', 1);
    t.hasResourceProperties('AWS::ApiGatewayV2::Api', { DisableExecuteApiEndpoint: true });
  }
});
