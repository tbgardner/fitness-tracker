import * as fs from 'fs';
import * as os from 'os';
import * as path from 'path';
import { App, Stack } from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { ENVIRONMENTS, REGION } from '../../lib/config';
import { FitnessStack, webAppDirContextKey } from '../../lib/fitness-stack';
import { FitnessWebHosting } from '../../lib/web-hosting/fitness-web-hosting';

// PLAN-001/TASK-11: web hosting (COMP-8, DES-001 §3) and the HTTP API's CORS origin (COMP-5, DES-001 §9).

/** A folder standing in for the built wasmJs app. */
function fakeWebAppDir(): string {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'web-app-'));
  fs.writeFileSync(path.join(dir, 'index.html'), '<!doctype html><title>test</title>');
  return dir;
}

function stackTemplate(environmentName: (typeof ENVIRONMENTS)[number], context: Record<string, string> = {}): Template {
  const app = new App({ context });
  const stack = new FitnessStack(app, `fitness-${environmentName}`, {
    environmentName,
    env: { account: '123456789012', region: REGION },
  });
  return Template.fromStack(stack);
}

describe('FitnessWebHosting', () => {
  const stack = new Stack(new App(), 'WebHostingTest', { env: { region: REGION } });
  new FitnessWebHosting(stack, 'WebHosting');
  const template = Template.fromStack(stack);

  test('the bucket is not public: all public access is blocked and objects are owned by the bucket owner', () => {
    template.resourceCountIs('AWS::S3::Bucket', 1);
    template.hasResourceProperties('AWS::S3::Bucket', {
      PublicAccessBlockConfiguration: {
        BlockPublicAcls: true,
        BlockPublicPolicy: true,
        IgnorePublicAcls: true,
        RestrictPublicBuckets: true,
      },
      OwnershipControls: { Rules: [{ ObjectOwnership: 'BucketOwnerEnforced' }] },
      WebsiteConfiguration: Match.absent(),
    });
  });

  test('the bucket policy lets only the CloudFront distribution read, and denies non-HTTPS requests', () => {
    const policies = Object.values(template.findResources('AWS::S3::BucketPolicy'));
    expect(policies).toHaveLength(1);
    const statements = policies[0].Properties.PolicyDocument.Statement as Array<Record<string, any>>;
    const allows = statements.filter((s) => s.Effect === 'Allow');
    expect(allows).toHaveLength(1);
    expect(allows[0].Principal).toEqual({ Service: 'cloudfront.amazonaws.com' });
    expect(allows[0].Action).toBe('s3:GetObject');
    expect(allows[0].Condition.StringEquals['AWS:SourceArn']).toBeDefined();
    expect(statements).toContainEqual(
      expect.objectContaining({ Effect: 'Deny', Condition: { Bool: { 'aws:SecureTransport': 'false' } } }),
    );
  });

  test('CloudFront reads the bucket with origin access control, serves HTTPS only, at its default address', () => {
    template.resourceCountIs('AWS::CloudFront::OriginAccessControl', 1);
    template.hasResourceProperties('AWS::CloudFront::Distribution', {
      DistributionConfig: {
        DefaultRootObject: 'index.html',
        DefaultCacheBehavior: { ViewerProtocolPolicy: 'redirect-to-https' },
        Origins: [Match.objectLike({ OriginAccessControlId: Match.anyValue() })],
        Aliases: Match.absent(),
        ViewerCertificate: Match.absent(),
      },
    });
  });

  test('without a web app folder nothing is uploaded', () => {
    template.resourceCountIs('Custom::CDKBucketDeployment', 0);
  });

  test('with a web app folder its files are uploaded to the bucket and the CloudFront cache is cleared', () => {
    const s = new Stack(new App(), 'WebHostingUploadTest', { env: { region: REGION } });
    new FitnessWebHosting(s, 'WebHosting', { webAppDir: fakeWebAppDir() });
    const t = Template.fromStack(s);
    t.resourceCountIs('Custom::CDKBucketDeployment', 1);
    t.hasResourceProperties('Custom::CDKBucketDeployment', {
      DestinationBucketName: { Ref: Match.stringLikeRegexp('^WebHostingBucket') },
      DistributionId: { Ref: Match.stringLikeRegexp('^WebHostingDistribution') },
      DistributionPaths: ['/*'],
      SystemMetadata: { 'cache-control': 'no-cache' },
    });
  });
});

describe.each(ENVIRONMENTS)('fitness-%s stack: web hosting and CORS', (environmentName) => {
  const template = stackTemplate(environmentName);
  const distributionId = Object.keys(template.findResources('AWS::CloudFront::Distribution'))[0];
  const webOrigin = { 'Fn::Join': ['', ['https://', { 'Fn::GetAtt': [distributionId, 'DomainName'] }]] };

  test('has one private bucket and one CloudFront distribution', () => {
    template.resourceCountIs('AWS::S3::Bucket', 1);
    template.resourceCountIs('AWS::CloudFront::Distribution', 1);
  });

  test("the HTTP API's only CORS origin is this stack's CloudFront address; headers Authorization and Content-Type", () => {
    template.resourceCountIs('AWS::ApiGatewayV2::Api', 1);
    template.hasResourceProperties('AWS::ApiGatewayV2::Api', {
      CorsConfiguration: {
        AllowOrigins: [webOrigin],
        AllowMethods: Match.arrayEquals(['GET', 'POST', 'PUT', 'DELETE']),
        AllowHeaders: Match.arrayEquals(['Authorization', 'Content-Type']),
      },
    });
  });

  test('FitnessHttpApi has no OPTIONS route, so preflight requests are answered from CORS without a token', () => {
    const routeKeys = Object.values(template.findResources('AWS::ApiGatewayV2::Route')).map((r) => r.Properties.RouteKey);
    expect(routeKeys.filter((k: string) => k.startsWith('OPTIONS '))).toEqual([]);
  });

  test('outputs ApiUrl next to UserPoolId, MobileAppClientId and WebAppClientId, and the web app address', () => {
    const outputs = template.findOutputs('*');
    expect(Object.keys(outputs)).toEqual(
      expect.arrayContaining(['UserPoolId', 'MobileAppClientId', 'WebAppClientId', 'ApiUrl', 'WebAppUrl']),
    );
    const apiId = Object.keys(template.findResources('AWS::ApiGatewayV2::Api'))[0];
    expect(outputs.ApiUrl.Value).toEqual({ 'Fn::GetAtt': [apiId, 'ApiEndpoint'] });
    expect(outputs.WebAppUrl.Value).toEqual(webOrigin);
  });

  test('uploads the web app only when the context key of this environment names a folder', () => {
    template.resourceCountIs('Custom::CDKBucketDeployment', 0);
    const withOwnKey = stackTemplate(environmentName, { [webAppDirContextKey(environmentName)]: fakeWebAppDir() });
    withOwnKey.resourceCountIs('Custom::CDKBucketDeployment', 1);
    const other = ENVIRONMENTS.find((e) => e !== environmentName)!;
    const withOtherKey = stackTemplate(environmentName, { [webAppDirContextKey(other)]: fakeWebAppDir() });
    withOtherKey.resourceCountIs('Custom::CDKBucketDeployment', 0);
  });
});
