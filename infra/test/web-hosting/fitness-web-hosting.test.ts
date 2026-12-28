import * as fs from 'fs';
import * as os from 'os';
import * as path from 'path';
import { App, Stack } from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { ENVIRONMENTS, REGION } from '../../lib/config';
import { FitnessStack, webAppDirContextKey } from '../../lib/fitness-stack';
import {
  ABOUT_DIR,
  FitnessWebHosting,
  PRIVACY_NOTICE_DIR,
  PRIVACY_NOTICE_REWRITE,
  webViewerRequest,
} from '../../lib/web-hosting/fitness-web-hosting';

// PLAN-001/TASK-11: web hosting (COMP-8, DES-001 §3) and the HTTP API's CORS origin (COMP-5, DES-001 §9).
// PLAN-001/TASK-33: the privacy notice at /privacy (COMP-8, DES-001 §3, D-10).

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
        DefaultRootObject: 'about.html',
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

describe('privacy notice at /privacy', () => {
  const rewrite = (uri: string): string =>
    new Function(`${PRIVACY_NOTICE_REWRITE}; return handler;`)()({ request: { uri } }).uri;

  test('the CloudFront function maps /privacy to the page and leaves every other address as it is', () => {
    expect(rewrite('/privacy')).toBe('/privacy.html');
    expect(rewrite('/privacy/')).toBe('/privacy.html');
    for (const uri of ['/', '/index.html', '/app.js', '/privacy.html', '/privacy-other', '/a/privacy', '/app/app.js', '/app/index.html', '/application']) {
      expect(rewrite(uri)).toBe(uri);
    }
  });

  test('the distribution runs that function on every viewer request', () => {
    const stack = new Stack(new App(), 'PrivacyTest', { env: { region: REGION } });
    new FitnessWebHosting(stack, 'WebHosting');
    const template = Template.fromStack(stack);
    template.resourceCountIs('AWS::CloudFront::Function', 1);
    template.hasResourceProperties('AWS::CloudFront::Function', {
      FunctionCode: PRIVACY_NOTICE_REWRITE,
      FunctionConfig: { Runtime: 'cloudfront-js-2.0' },
    });
    template.hasResourceProperties('AWS::CloudFront::Distribution', {
      DistributionConfig: {
        DefaultCacheBehavior: {
          FunctionAssociations: [{ EventType: 'viewer-request', FunctionARN: Match.anyValue() }],
        },
      },
    });
  });

  test('the page is uploaded together with the web app, in the one deployment', () => {
    const app = new App();
    const stack = new Stack(app, 'PrivacyUploadTest', { env: { region: REGION } });
    new FitnessWebHosting(stack, 'WebHosting', { webAppDir: fakeWebAppDir() });
    const assembly = app.synth();
    const deployments = Object.values(Template.fromStack(stack).findResources('Custom::CDKBucketDeployment'));
    expect(deployments).toHaveLength(1);
    const keys = deployments[0].Properties.SourceObjectKeys as string[];
    expect(keys).toHaveLength(1);
    const root = path.join(assembly.directory, `asset.${keys[0].replace('.zip', '')}`);
    // ARCH-007 D-1: the web app in the folder app/, the pages at the top. The three app pictures are published (PLAN-007/TASK-15);
    // the notes in web/about/PICTURES.md are not.
    expect(fs.readdirSync(root).sort()).toEqual(['about-barlow-condensed-OFL.txt', 'about-barlow-condensed-bold.ttf', 'about.html',
      'app', 'calendar.webp', 'privacy.html', 'records.webp', 'sign-in-start.html', 'workout.webp']);
    expect(fs.readdirSync(path.join(root, 'app'))).toEqual(['index.html']);
  });

  test('the page has no value left to fill in', () => {
    expect(fs.readFileSync(path.join(PRIVACY_NOTICE_DIR, 'privacy.html'), 'utf8')).not.toContain('TO BE CONFIRMED');
  });

  test('the contact is the contact address, as text and as a mail link, and the only email address on the page', () => {
    const page = fs.readFileSync(path.join(PRIVACY_NOTICE_DIR, 'privacy.html'), 'utf8');
    expect(page).toContain('<a href="mailto:contact@fiare.app">contact@fiare.app</a>');
    const addresses = page.match(/[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/g) ?? [];
    expect(new Set(addresses)).toEqual(new Set(['contact@fiare.app']));
  });

  test('the page names the product Fiare, in its title and its text, and not "Fitness tracker"', () => {
    const page = fs.readFileSync(path.join(PRIVACY_NOTICE_DIR, 'privacy.html'), 'utf8');
    expect(page).toContain('<title>Privacy notice – Fiare</title>');
    expect(page).toContain('the Fiare apps (Android, iOS and web)');
    expect(page).not.toMatch(/fitness tracker/i);
  });

  test('the page states its version, the same in the meta tag, in the text and in what the app sends at sign-up', () => {
    const page = fs.readFileSync(path.join(PRIVACY_NOTICE_DIR, 'privacy.html'), 'utf8');
    const version = /<meta name="privacy-notice-version" content="(\d{4}-\d{2}-\d{2})">/.exec(page)?.[1];
    expect(version).toBeDefined();
    expect(page).toContain(`<p>Version ${version}</p>`);
    // The app (COMP-2, COMP-3) stores this value with the account (DES-001 D-7). It is only read here.
    const signUpScreen = fs.readFileSync(
      path.join(__dirname, '../../../app/src/commonMain/kotlin/io/github/tbgardner/fitness/app/auth/SignUpScreen.kt'),
      'utf8',
    );
    expect(/const val PRIVACY_NOTICE_VERSION = "([^"]*)"/.exec(signUpScreen)?.[1]).toBe(version);
  });
});

// The home page of Fiare's Google sign-in. Google's brand verification reads it: https://support.google.com/cloud/answer/13807376
// ARCH-007 D-1: /app answers 301 to /app/ (with its query string), /app/ is the web app's file; the www host leads to the web host first.
describe('the rules for /app', () => {
  const handle = (code: string, request: Record<string, unknown>): any => new Function(`${code}; return handler;`)()({ request });
  const plain = PRIVACY_NOTICE_REWRITE;
  const withWww = webViewerRequest({ hosts: ['www.fiare.app'], to: 'fiare.app' });

  test('/app answers 301 to /app/, and keeps the query string as it is', () => {
    const answer = handle(plain, { uri: '/app', querystring: {} });
    expect(answer).toMatchObject({ statusCode: 301, headers: { location: { value: '/app/' } } });
    const query = { code: { value: 'a%2Fb' }, state: { value: 'x' }, flag: { value: '' }, 1: { value: 'first' } };
    expect(handle(plain, { uri: '/app', querystring: query }).headers.location.value).toBe('/app/?1=first&code=a%2Fb&state=x&flag');
    const many = { tag: { value: 'a', multiValue: [{ value: 'a' }, { value: 'b' }] } };
    expect(handle(plain, { uri: '/app', querystring: many }).headers.location.value).toBe('/app/?tag=a&tag=b');
    expect(handle(plain, { uri: '/app' }).headers.location.value).toBe('/app/');
  });

  test('/app/ becomes the web app file, with its query string untouched', () => {
    const request = { uri: '/app/', querystring: { code: { value: 'c' } } };
    expect(handle(plain, request)).toEqual({ uri: '/app/index.html', querystring: { code: { value: 'c' } } });
  });

  test('the www host leads to the web host with the same path and query, before the other rules', () => {
    const headers = { host: { value: 'WWW.fiare.app' } };
    expect(handle(withWww, { uri: '/app', headers, querystring: { a: { value: '1' } } }).headers.location.value)
      .toBe('https://fiare.app/app?a=1');
    expect(handle(withWww, { uri: '/app/', headers, querystring: {} }).headers.location.value).toBe('https://fiare.app/app/');
    expect(handle(withWww, { uri: '/', headers }).headers.location.value).toBe('https://fiare.app/');
    expect(handle(withWww, { uri: '/about', headers }).headers.location.value).toBe('https://fiare.app/about');
    // The web host itself gets the rules.
    const own = { host: { value: 'fiare.app' } };
    expect(handle(withWww, { uri: '/app/', headers: own }).uri).toBe('/app/index.html');
    expect(handle(withWww, { uri: '/app', headers: own, querystring: {} }).headers.location.value).toBe('/app/');
  });
});

describe('public page at /about', () => {
  const page = fs.readFileSync(path.join(ABOUT_DIR, 'about.html'), 'utf8');

  test('the CloudFront function maps /about to the page and leaves similar addresses as they are', () => {
    const rewrite = (uri: string): string =>
      new Function(`${PRIVACY_NOTICE_REWRITE}; return handler;`)()({ request: { uri } }).uri;
    expect(rewrite('/about')).toBe('/about.html');
    expect(rewrite('/about/')).toBe('/about.html');
    for (const uri of ['/about.html', '/about-other', '/a/about']) {
      expect(rewrite(uri)).toBe(uri);
    }
  });

  test('it is complete without JavaScript: one inline script, no other host, no meta redirect', () => {
    expect([...page.matchAll(/<script\b([^>]*)>/gi)].map((match) => match[1].trim())).toEqual(['']);
    expect(page).not.toMatch(/http-equiv/i);
    expect(page).not.toMatch(/https?:\/\/(?!support\.google\.com\/cloud\/answer\/13807376)/i);
  });

  // ARCH-007 D-2: the script of the page's head, run with a faked browser.
  const script = /<script>([\s\S]*?)<\/script>/.exec(page)![1];
  const run = (pathname: string, storage: 'none' | 'broken' | Record<string, string>, now = 1_800_000_000_000) => {
    const replaced: string[] = [];
    const root = { style: { visibility: '' } };
    const location = { pathname, replace: (address: string) => replaced.push(address) };
    const localStorage = {
      getItem: (key: string) => {
        if (storage === 'broken') throw new Error('storage is blocked');
        return storage === 'none' ? null : (storage[key] ?? null);
      },
    };
    new Function('location', 'localStorage', 'document', 'Date', script)(
      location, localStorage, { documentElement: root }, { now: () => now });
    return { replaced, hidden: root.style.visibility === 'hidden' };
  };

  test('script: at the root with a login that has not ended, it hides the page and opens the app', () => {
    expect(run('/', { 'fitness.auth.endsAt': '1800000000001' })).toEqual({ replaced: ['/app/'], hidden: true });
  });

  test('script: at the root with a login past its end, it does nothing', () => {
    expect(run('/', { 'fitness.auth.endsAt': '1799999999999' })).toEqual({ replaced: [], hidden: false });
    expect(run('/', { 'fitness.auth.endsAt': 'soon' })).toEqual({ replaced: [], hidden: false });
  });

  test('script: at the root without a login or when storage cannot be read, it does nothing', () => {
    expect(run('/', 'none')).toEqual({ replaced: [], hidden: false });
    expect(run('/', 'broken')).toEqual({ replaced: [], hidden: false });
  });

  test('script: at /about with a login, it does nothing', () => {
    for (const pathname of ['/about', '/about/']) {
      expect(run(pathname, { 'fitness.auth.endsAt': '1800000000001' })).toEqual({ replaced: [], hidden: false });
    }
  });

  test('script: it never reads a token', () => {
    expect(script).not.toMatch(/refreshToken|accessToken|idToken/);
  });

  test('it names Fiare, says what Google data is used for and links the privacy notice', () => {
    expect(page).toContain('<title>Fiare – a workout log for lifters</title>');
    expect(page).toContain('Fiare is a workout log for people who lift weights.');
    expect(page).toContain('<h2>Your account</h2>');
    expect(page).toContain('<a href="/privacy">privacy notice</a>');
    expect(page).toContain('<a class="button" href="/app/">Get started</a>');
  });

  test('every file it loads is published with it or with the web app', () => {
    const loaded = [...page.matchAll(/(?:<link[^>]* href=|url\()"([^"]+)"/g)].map((match) => match[1]);
    expect(loaded).toContain('/about-barlow-condensed-bold.ttf');
    for (const file of loaded) {
      const folders = [ABOUT_DIR, path.join(__dirname, '../../../app/src/wasmJsMain/resources')];
      expect(folders.some((folder) => fs.existsSync(path.join(folder, file)))).toBe(true);
    }
  });
});

describe.each(ENVIRONMENTS)('fitness-%s stack: web hosting and CORS', (environmentName) => {
  const template = stackTemplate(environmentName);
  const distributionId = Object.keys(template.findResources('AWS::CloudFront::Distribution'))[0];
  const webOrigin = { 'Fn::Join': ['', ['https://', { 'Fn::GetAtt': [distributionId, 'DomainName'] }]] };

  test('has one private bucket and one CloudFront distribution', () => {
    template.resourceCountIs('AWS::CloudFront::Distribution', 1);
    // The web app's bucket is the one CloudFront reads. ARCH-003 D-6 adds a bucket for received mail, in prod only: it is accepted
    // here but not required (infra/test/identity/ requires it). Any other bucket fails, and so does one that isn't private.
    const buckets = template.findResources('AWS::S3::Bucket');
    const origins = template.findResources('AWS::CloudFront::Distribution')[distributionId].Properties.DistributionConfig.Origins;
    const webBuckets = Object.keys(buckets).filter((id) => JSON.stringify(origins).includes(`"${id}"`));
    expect(webBuckets).toHaveLength(1);
    const otherBuckets = Object.keys(buckets).filter((id) => !webBuckets.includes(id));
    const unexpected = otherBuckets.filter((id) => environmentName !== 'prod' || !id.startsWith('MailForwarder'));
    expect(unexpected).toEqual([]);
    expect(otherBuckets.length).toBeLessThanOrEqual(1);
    for (const bucket of Object.values(buckets)) {
      expect(bucket.Properties.PublicAccessBlockConfiguration).toEqual({
        BlockPublicAcls: true,
        BlockPublicPolicy: true,
        IgnorePublicAcls: true,
        RestrictPublicBuckets: true,
      });
    }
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
