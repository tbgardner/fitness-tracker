import { App } from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { ADDRESSES, EDGE_REGION, HOSTED_ZONE_ID, REGION } from '../../lib/config';
import { EdgeStack } from '../../lib/domain/edge-stack';
import { FitnessStack } from '../../lib/fitness-stack';
import { buildApp } from '../../bin/fitness';

// PLAN-003/TASK-14, ARCH-003 D-4 and §3.1: dev's API is served at api.dev.fiare.app (CP-003/US-7.AC-2, BR-2).
describe('dev API address', () => {
  const app = new App();
  const env = { account: '111111111111' };
  const edge = new EdgeStack(app, 'fitness-dev-edge', { environmentName: 'dev', env: { ...env, region: EDGE_REGION } });
  const stack = new FitnessStack(app, 'fitness-dev', {
    environmentName: 'dev',
    env: { ...env, region: REGION },
    crossRegionReferences: true,
    webCertificate: edge.certificate,
  });
  const template = Template.fromStack(stack);
  const host = ADDRESSES.dev.apiHost;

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

  test('CORS allows one origin: the dev web address', () => {
    template.hasResourceProperties('AWS::ApiGatewayV2::Api', {
      CorsConfiguration: Match.objectLike({ AllowOrigins: [`https://${ADDRESSES.dev.webHost}`] }),
    });
  });

  test('ApiUrl is the API address', () => {
    template.hasOutput('ApiUrl', { Value: `https://${host}` });
  });

  test('the app builds dev with the API domain and prod, for now, without it', () => {
    const built = buildApp(new App());
    const prod = Template.fromStack(built.node.findChild('fitness-prod') as FitnessStack);
    prod.resourceCountIs('AWS::ApiGatewayV2::DomainName', 0);
    prod.hasResourceProperties('AWS::ApiGatewayV2::Api', { DisableExecuteApiEndpoint: Match.absent() });
  });
});
