import { App } from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { ADDRESSES, EDGE_REGION, HOSTED_ZONE_ID, REGION } from '../../lib/config';
import { EdgeStack } from '../../lib/domain/edge-stack';
import { FitnessStack } from '../../lib/fitness-stack';
import { PRIVACY_NOTICE_REWRITE } from '../../lib/web-hosting/fitness-web-hosting';
import { buildApp } from '../../bin/fitness';

// PLAN-003/TASK-13, ARCH-003 D-3 and §3.1: dev is served at dev.fiare.app (CP-003/US-6.AC-1, NFR-1).
describe('dev web address', () => {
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
  const host = ADDRESSES.dev.webHost;

  test('the distribution has the web host as alternate domain name, the edge certificate and redirects to HTTPS', () => {
    template.hasResourceProperties('AWS::CloudFront::Distribution', {
      DistributionConfig: Match.objectLike({
        Aliases: [host],
        ViewerCertificate: Match.objectLike({ AcmCertificateArn: Match.anyValue(), SslSupportMethod: 'sni-only' }),
        DefaultCacheBehavior: Match.objectLike({ ViewerProtocolPolicy: 'redirect-to-https' }),
      }),
    });
  });

  test('A and AAAA alias records point the host at the distribution, in the domain hosted zone', () => {
    for (const type of ['A', 'AAAA']) {
      template.hasResourceProperties('AWS::Route53::RecordSet', {
        Name: `${host}.`,
        Type: type,
        HostedZoneId: HOSTED_ZONE_ID,
        AliasTarget: Match.objectLike({ DNSName: Match.anyValue() }),
      });
    }
  });

  test('WebAppUrl and the only CORS origin are the web address', () => {
    template.hasOutput('WebAppUrl', { Value: `https://${host}` });
    template.hasResourceProperties('AWS::ApiGatewayV2::Api', {
      CorsConfiguration: Match.objectLike({ AllowOrigins: [`https://${host}`] }),
    });
  });

  test('the /privacy rewrite is unchanged', () => {
    expect(PRIVACY_NOTICE_REWRITE).toContain("request.uri = '/privacy.html'");
  });

  test('the app builds dev with the certificate and prod without it', () => {
    const built = buildApp(new App());
    const dev = Template.fromStack(built.node.findChild('fitness-dev') as FitnessStack);
    const prod = Template.fromStack(built.node.findChild('fitness-prod') as FitnessStack);
    dev.hasOutput('WebAppUrl', { Value: `https://${host}` });
    prod.hasResourceProperties('AWS::CloudFront::Distribution', { DistributionConfig: { Aliases: Match.absent() } });
  });
});
