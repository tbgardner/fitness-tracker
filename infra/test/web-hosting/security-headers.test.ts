import * as crypto from 'crypto';
import * as fs from 'fs';
import * as os from 'os';
import * as path from 'path';
import { App, Stack } from 'aws-cdk-lib';
import { Template } from 'aws-cdk-lib/assertions';
import { ENVIRONMENTS, REGION } from '../../lib/config';
import { buildApp } from '../../bin/fitness';
import { FitnessStack } from '../../lib/fitness-stack';
import { FitnessWebHosting, INLINE_SCRIPT_FILES } from '../../lib/web-hosting/fitness-web-hosting';
import { inlineScriptHashes, inlineScripts, scriptHash } from '../../lib/web-hosting/security-headers';

// PLAN-007/TASK-22: ARCH-007 D-8, the security headers of every file (CP-007/NFR-3).

function policyOf(template: Template): Record<string, any> {
  const policies = template.findResources('AWS::CloudFront::ResponseHeadersPolicy');
  expect(Object.keys(policies)).toHaveLength(1);
  return Object.values(policies)[0].Properties.ResponseHeadersPolicyConfig.SecurityHeadersConfig;
}

function directives(csp: string): Record<string, string[]> {
  return Object.fromEntries(
    csp.split(';').map((part) => {
      const [name, ...sources] = part.trim().split(/\s+/);
      return [name, sources];
    }),
  );
}

describe('security headers (D-8)', () => {
  const stack = new Stack(new App(), 'HeadersTest', { env: { region: REGION } });
  const hosting = new FitnessWebHosting(stack, 'WebHosting', {
    connectOrigins: ['https://api.example.com', 'https://cognito-idp.eu-central-1.amazonaws.com', 'https://auth.example.com'],
  });
  const template = Template.fromStack(stack);
  const config = policyOf(template);
  const csp = directives(config.ContentSecurityPolicy.ContentSecurityPolicy);

  test('the distribution sends the one policy with every file (the default behaviour)', () => {
    const [id] = Object.keys(template.findResources('AWS::CloudFront::ResponseHeadersPolicy'));
    template.hasResourceProperties('AWS::CloudFront::Distribution', {
      DistributionConfig: { DefaultCacheBehavior: { ResponseHeadersPolicyId: { Ref: id } } },
    });
    expect(hosting.distribution.node.id).toBe('Distribution');
    // One behaviour: no second cache behaviour with its own headers.
    const distribution = Object.values(template.findResources('AWS::CloudFront::Distribution'))[0] as any;
    expect(distribution.Properties.DistributionConfig.CacheBehaviors).toBeUndefined();
  });

  test('nosniff, no referrer and HSTS, each overriding the origin', () => {
    expect(config.ContentTypeOptions).toEqual({ Override: true });
    expect(config.ReferrerPolicy).toEqual({ ReferrerPolicy: 'no-referrer', Override: true });
    expect(config.StrictTransportSecurity).toEqual({
      AccessControlMaxAgeSec: 31536000,
      IncludeSubdomains: true,
      Override: true,
    });
    expect(config.ContentSecurityPolicy.Override).toBe(true);
  });

  test('scripts: the own address, WebAssembly and the two inline scripts by hash, nothing else', () => {
    const hashes = INLINE_SCRIPT_FILES.flatMap((file) => inlineScripts(file)).map(scriptHash);
    expect(hashes).toHaveLength(2);
    expect(csp['script-src']).toEqual(["'self'", "'wasm-unsafe-eval'", ...hashes]);
    expect(csp['script-src']).not.toContain("'unsafe-inline'");
    expect(csp['script-src']).not.toContain("'unsafe-eval'");
  });

  test('connections: the own address, the API, Cognito and the sign-in address', () => {
    expect(csp['connect-src']).toEqual([
      "'self'",
      'https://api.example.com',
      'https://cognito-idp.eu-central-1.amazonaws.com',
      'https://auth.example.com',
    ]);
  });

  test('pictures and fonts: the own address or memory; styles inline; no frames, plugins or foreign forms', () => {
    expect(csp['default-src']).toEqual(["'self'"]);
    expect(csp['img-src']).toEqual(["'self'", 'data:', 'blob:']);
    expect(csp['font-src']).toEqual(["'self'", 'data:', 'blob:']);
    expect(csp['style-src']).toEqual(["'self'", "'unsafe-inline'"]);
    expect(csp['frame-src']).toEqual(["'none'"]);
    expect(csp['frame-ancestors']).toEqual(["'none'"]);
    expect(csp['object-src']).toEqual(["'none'"]);
    expect(csp['base-uri']).toEqual(["'self'"]);
    expect(csp['form-action']).toEqual(["'self'"]);
  });

  test('the hashes are those of the files: SHA-256 of the script text, base64', () => {
    const about = fs.readFileSync(INLINE_SCRIPT_FILES[0], 'utf8');
    const text = about.slice(about.indexOf('<script>') + '<script>'.length, about.indexOf('</script>'));
    expect(scriptHash(text)).toBe(`'sha256-${crypto.createHash('sha256').update(text).digest('base64')}'`);
    expect(csp['script-src']).toContain(scriptHash(text));
  });
});

describe('inline script hashes follow the files', () => {
  function page(script: string): string {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'inline-'));
    const file = path.join(dir, 'page.html');
    fs.writeFileSync(file, `<html><head><script src="app.js"></script><script>${script}</script></head></html>`);
    return file;
  }

  test('a changed inline script changes its hash; a script with src is not hashed', () => {
    const before = inlineScriptHashes([page('var a = 1;')]);
    const after = inlineScriptHashes([page('var a = 2;')]);
    expect(before).toHaveLength(1);
    expect(after).toHaveLength(1);
    expect(after[0]).not.toBe(before[0]);
    expect(inlineScriptHashes([page('var a = 1;')])).toEqual(before);
  });

  test('a file without an inline script is an error', () => {
    const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'inline-'));
    const file = path.join(dir, 'page.html');
    fs.writeFileSync(file, '<html><script src="app.js"></script></html>');
    expect(() => inlineScriptHashes([file])).toThrow(/no inline script/);
  });
});

describe.each([
  ['dev', 'api.dev.fiare.app', 'auth.dev.fiare.app'],
  ['prod', 'api.fiare.app', 'auth.fiare.app'],
])('%s stack as deployed (with its certificates)', (name, apiHost, authHost) => {
  test('connects only to its own address, API, Cognito and sign-in host', () => {
    const stack = buildApp(new App()).node.findChild(`fitness-${name}`) as FitnessStack;
    const csp = directives(policyOf(Template.fromStack(stack)).ContentSecurityPolicy.ContentSecurityPolicy);
    expect(csp['connect-src']).toEqual([
      "'self'",
      `https://${apiHost}`,
      `https://cognito-idp.${REGION}.amazonaws.com`,
      `https://${authHost}`,
    ]);
  });
});

describe.each(ENVIRONMENTS)('%s stack without certificates', (environmentName) => {
  test('has no API origin, and no generated address', () => {
    const stack = new FitnessStack(new App(), `fitness-${environmentName}`, {
      environmentName,
      env: { account: '123456789012', region: REGION },
    });
    const csp = directives(policyOf(Template.fromStack(stack)).ContentSecurityPolicy.ContentSecurityPolicy);
    expect(csp['connect-src']).toHaveLength(3);
    expect(csp['connect-src']).toContain(`https://cognito-idp.${REGION}.amazonaws.com`);
  });
});
