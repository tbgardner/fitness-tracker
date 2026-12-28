import { App } from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { ADDRESSES, EDGE_REGION, HOSTED_ZONE_ID, REGION } from '../../lib/config';
import { EdgeStack } from '../../lib/domain/edge-stack';
import { FitnessStack } from '../../lib/fitness-stack';
import { PRIVACY_NOTICE_REWRITE, webViewerRequest } from '../../lib/web-hosting/fitness-web-hosting';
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

  test('the app builds dev and prod with their certificates', () => {
    const built = buildApp(new App());
    const dev = Template.fromStack(built.node.findChild('fitness-dev') as FitnessStack);
    const prod = Template.fromStack(built.node.findChild('fitness-prod') as FitnessStack);
    dev.hasOutput('WebAppUrl', { Value: `https://${host}` });
    dev.hasOutput('AppUrl', { Value: `https://${host}/` });
    prod.hasOutput('AppUrl', { Value: 'https://fiare.app/' });
    prod.hasOutput('WebAppUrl', { Value: 'https://fiare.app' });
  });
});

// PLAN-003/TASK-16, ARCH-003 D-3: prod is served at fiare.app, and www.fiare.app redirects (CP-003/US-1.AC-1 to AC-5, US-2.AC-1).
describe('prod web address', () => {
  const app = new App();
  const env = { account: '111111111111' };
  const edge = new EdgeStack(app, 'fitness-prod-edge', { environmentName: 'prod', env: { ...env, region: EDGE_REGION } });
  const stack = new FitnessStack(app, 'fitness-prod', {
    environmentName: 'prod',
    env: { ...env, region: REGION },
    crossRegionReferences: true,
    webCertificate: edge.certificate,
  });
  const template = Template.fromStack(stack);

  test('the distribution has fiare.app and www.fiare.app, the edge certificate, and redirects to HTTPS', () => {
    template.hasResourceProperties('AWS::CloudFront::Distribution', {
      DistributionConfig: Match.objectLike({
        Aliases: ['fiare.app', 'www.fiare.app'],
        ViewerCertificate: Match.objectLike({ AcmCertificateArn: Match.anyValue(), SslSupportMethod: 'sni-only' }),
        DefaultCacheBehavior: Match.objectLike({ ViewerProtocolPolicy: 'redirect-to-https' }),
      }),
    });
  });

  test('A and AAAA alias records for both hosts', () => {
    for (const host of ['fiare.app', 'www.fiare.app']) {
      for (const type of ['A', 'AAAA']) {
        template.hasResourceProperties('AWS::Route53::RecordSet', {
          Name: `${host}.`,
          Type: type,
          HostedZoneId: HOSTED_ZONE_ID,
          AliasTarget: Match.objectLike({ DNSName: Match.anyValue() }),
        });
      }
    }
  });

  test('WebAppUrl and the only CORS origin are https://fiare.app', () => {
    template.hasOutput('WebAppUrl', { Value: 'https://fiare.app' });
    template.hasResourceProperties('AWS::ApiGatewayV2::Api', {
      CorsConfiguration: Match.objectLike({ AllowOrigins: ['https://fiare.app'] }),
    });
  });

  test('the distribution runs the redirect function', () => {
    template.hasResourceProperties('AWS::CloudFront::Function', {
      FunctionCode: webViewerRequest({ hosts: ['www.fiare.app'], to: 'fiare.app' }),
    });
  });
});

// TC-1.5.2 (unit): the viewer-request function redirects www with the same path and query.
describe('TST-003 TC-1.5.2 www redirects to the web address with path and query', () => {
  const code = webViewerRequest({ hosts: ['www.fiare.app'], to: 'fiare.app' });
  type Result = { statusCode?: number; headers?: { location: { value: string } }; uri?: string };
  const run = (host: string, uri: string, querystring: Record<string, unknown> = {}): Result =>
    new Function(`${code}; return handler;`)()({ request: { uri, querystring, headers: { host: { value: host } } } });

  test.each([
    ['/privacy', {}, 'https://fiare.app/privacy'],
    ['/', { from: { value: 'link' } }, 'https://fiare.app/?from=link'],
    ['/privacy', { from: { value: 'a%20link' }, n: { value: '2' } }, 'https://fiare.app/privacy?from=a%20link&n=2'],
    ['/', { flag: { value: '' } }, 'https://fiare.app/?flag'],
    ['/', { a: { value: '1', multiValue: [{ value: '1' }, { value: '2' }] } }, 'https://fiare.app/?a=1&a=2'],
  ])('TST-003 TC-1.5.2 www %s %j answers 301 to %s', (uri, query, expected) => {
    const result = run('www.fiare.app', uri, query);
    expect(result.statusCode).toBe(301);
    expect(result.headers?.location.value).toBe(expected);
  });

  test('TST-003 TC-1.5.2 the apex host keeps the /privacy rewrite and is not redirected', () => {
    expect(run('fiare.app', '/privacy').uri).toBe('/privacy.html');
    expect(run('fiare.app', '/', { a: { value: '1' } }).statusCode).toBeUndefined();
  });
});
