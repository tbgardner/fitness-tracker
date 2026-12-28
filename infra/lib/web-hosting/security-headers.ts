import * as crypto from 'crypto';
import * as fs from 'fs';
import { Duration } from 'aws-cdk-lib';
import { HeadersReferrerPolicy, ResponseHeadersPolicy } from 'aws-cdk-lib/aws-cloudfront';
import { Construct } from 'constructs';

/**
 * ARCH-007 D-8: the headers CloudFront sends with every file of the web address, from one behaviour. Inline scripts are allowed only
 * by their hash, which is computed here from the files the CDK uploads, so a changed script changes the policy in the same deploy.
 */

/** The content of every inline script (a `<script>` without `src`) in the HTML [file], exactly as the browser hashes it. */
export function inlineScripts(file: string): string[] {
  const html = fs.readFileSync(file, 'utf8');
  const found: string[] = [];
  const pattern = /<script(\s[^>]*)?>([\s\S]*?)<\/script>/gi;
  for (let match = pattern.exec(html); match !== null; match = pattern.exec(html)) {
    if (!/\ssrc\s*=/i.test(match[1] ?? '')) found.push(match[2]);
  }
  return found;
}

/** The CSP source of one inline script: `'sha256-<base64 of the SHA-256 of its text>'`. */
export function scriptHash(content: string): string {
  return `'sha256-${crypto.createHash('sha256').update(content, 'utf8').digest('base64')}'`;
}

/** The hashes of every inline script in [files]. A file without one is an error: the policy would carry a hash for nothing. */
export function inlineScriptHashes(files: readonly string[]): string[] {
  return files.flatMap((file) => {
    const scripts = inlineScripts(file);
    if (scripts.length === 0) throw new Error(`${file} has no inline script to hash (ARCH-007 D-8)`);
    return scripts.map(scriptHash);
  });
}

export interface ContentSecurityPolicyProps {
  /** The hashes of the inline scripts of the home page and the start page (`inlineScriptHashes`). */
  readonly scriptHashes: readonly string[];
  /** The origins besides the own address that the page may connect to: the API, Cognito and the sign-in address. */
  readonly connectOrigins: readonly string[];
}

/** The content security policy of ARCH-007 D-8, one line. */
export function contentSecurityPolicy(props: ContentSecurityPolicyProps): string {
  return [
    `default-src 'self'`,
    `script-src 'self' 'wasm-unsafe-eval' ${props.scriptHashes.join(' ')}`.trim(),
    // The pages and Compose set styles inline (D-8).
    `style-src 'self' 'unsafe-inline'`,
    `img-src 'self' data: blob:`,
    `font-src 'self' data: blob:`,
    `connect-src ${['\'self\'', ...props.connectOrigins].join(' ')}`,
    `frame-src 'none'`,
    `frame-ancestors 'none'`,
    `object-src 'none'`,
    `base-uri 'self'`,
    `form-action 'self'`,
  ].join('; ');
}

/** One year; every host of the web address is https only. */
export const HSTS_SECONDS = 31536000;

/** The response headers policy of ARCH-007 D-8: the content security policy, nosniff, no referrer and HSTS. */
export function securityHeadersPolicy(scope: Construct, id: string, props: ContentSecurityPolicyProps): ResponseHeadersPolicy {
  return new ResponseHeadersPolicy(scope, id, {
    securityHeadersBehavior: {
      contentSecurityPolicy: { contentSecurityPolicy: contentSecurityPolicy(props), override: true },
      contentTypeOptions: { override: true },
      referrerPolicy: { referrerPolicy: HeadersReferrerPolicy.NO_REFERRER, override: true },
      strictTransportSecurity: { accessControlMaxAge: Duration.seconds(HSTS_SECONDS), includeSubdomains: true, override: true },
    },
  });
}
