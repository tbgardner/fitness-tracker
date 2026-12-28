import * as path from 'path';
import {
  Distribution,
  Function as CloudFrontFunction,
  FunctionCode,
  FunctionEventType,
  FunctionRuntime,
  ViewerProtocolPolicy,
} from 'aws-cdk-lib/aws-cloudfront';
import { S3BucketOrigin } from 'aws-cdk-lib/aws-cloudfront-origins';
import { ICertificate } from 'aws-cdk-lib/aws-certificatemanager';
import { ARecord, AaaaRecord, RecordTarget } from 'aws-cdk-lib/aws-route53';
import { CloudFrontTarget } from 'aws-cdk-lib/aws-route53-targets';
import { domainHostedZone } from '../domain/hosted-zone';
import { BlockPublicAccess, Bucket, BucketEncryption, ObjectOwnership } from 'aws-cdk-lib/aws-s3';
import { inlineScriptHashes, securityHeadersPolicy } from './security-headers';
import { BucketDeployment, CacheControl, Source } from 'aws-cdk-lib/aws-s3-deployment';
import { Construct } from 'constructs';

/** The folder with the privacy notice page, `privacy.html`; every file in it is published next to the web app. */
export const PRIVACY_NOTICE_DIR = path.join(__dirname, '../../../web/privacy');
/** The folder with the public page about Fiare, `about.html`, and its font and pictures; every file in it is published next to the web app, except the notes (`*.md`, PLAN-007/TASK-15). */
export const ABOUT_DIR = path.join(__dirname, '../../../web/about');
/** The folder with the sign-in start page, `sign-in-start.html` (ARCH-004 D-11); every file in it is published next to the web app. */
export const SIGN_IN_START_DIR = path.join(__dirname, '../../../web/sign-in');

/**
 * The CloudFront viewer-request function (ARCH-003 D-3). For a redirect host (prod: `www.fiare.app`) it answers 301 to the web
 * host with the same path and query string. Every other request gets the page rewrites: `/privacy` and `/about` (with or without a
 * trailing slash) become the page's object key, because the private bucket has no index documents.
 *
 * The query string is rebuilt from CloudFront's parsed form without decoding or encoding it. A parameter without a value is
 * written without `=`. Parameters with number-like names come first (object key order).
 */
export function webViewerRequest(redirect?: { readonly hosts: readonly string[]; readonly to: string }): string {
  const redirectBlock = redirect
    ? `
  var host = request.headers && request.headers.host ? request.headers.host.value.toLowerCase() : '';
  if (${JSON.stringify(redirect.hosts)}.indexOf(host) !== -1) {
    var parts = [];
    var query = request.querystring || {};
    Object.keys(query).forEach(function (name) {
      var entry = query[name];
      var values = entry.multiValue ? entry.multiValue.map(function (item) { return item.value; }) : [entry.value];
      values.forEach(function (value) {
        parts.push(value === undefined || value === '' ? name : name + '=' + value);
      });
    });
    var location = ${JSON.stringify('https://' + redirect.to)} + request.uri + (parts.length > 0 ? '?' + parts.join('&') : '');
    return { statusCode: 301, statusDescription: 'Moved Permanently', headers: { location: { value: location } } };
  }`
    : '';
  return `function handler(event) {
  var request = event.request;${redirectBlock}
  if (request.uri === '/privacy' || request.uri === '/privacy/') {
    request.uri = '/privacy.html';
  }
  if (request.uri === '/about' || request.uri === '/about/') {
    request.uri = '/about.html';
  }
  return request;
}`;
}

/** The function without a redirect host (dev): only the `/privacy` and `/about` rewrites. */
export const PRIVACY_NOTICE_REWRITE = webViewerRequest();

/** The two pages with an inline script, which the content security policy allows by hash (ARCH-007 D-8). */
export const INLINE_SCRIPT_FILES: readonly string[] = [
  path.join(ABOUT_DIR, 'about.html'),
  path.join(SIGN_IN_START_DIR, 'sign-in-start.html'),
];

export interface FitnessWebHostingProps {
  /**
   * The origins besides the web address that the pages may connect to (ARCH-007 D-8): the API, Cognito and the sign-in address.
   * They are in the content security policy's `connect-src`.
   */
  readonly connectOrigins?: readonly string[];
  /**
   * The folder with the built web app (the wasmJs production distribution, D-2). When given, its files and the privacy notice page
   * are uploaded to the bucket and the distribution's cache is cleared. When not given, nothing is uploaded and the files already
   * in the bucket stay.
   */
  readonly webAppDir?: string;
  /**
   * The web address (ARCH-003 D-3, §3.1): the host becomes the distribution's alternate domain name, with the edge certificate
   * (us-east-1, D-2) and A and AAAA alias records in the domain's hosted zone. Without it, the distribution keeps its
   * generated distribution address.
   */
  readonly domain?: {
    readonly webHost: string;
    /** Hosts that only redirect to the web host (prod: `www`); they get alias records and alternate domain names too. */
    readonly redirectHosts?: readonly string[];
    readonly certificate: ICertificate;
  };
}

/**
 * COMP-8: the web app's static files in a private S3 bucket, served only through a CloudFront distribution at its default
 * generated distribution address (DES-001 §3, Q-1). CloudFront reads the bucket with origin access control; viewers get HTTPS only
 * (DES-001 §9). CloudFront serves only static files (DES-001 §8, SPEC-001/NFR-3). The privacy notice is at `/privacy`, the
 * privacy-policy URL the app stores require (DES-001 §3, D-10). The public page about Fiare is at `/about`, the home page that
 * Google's brand verification requires.
 */
export class FitnessWebHosting extends Construct {
  readonly bucket: Bucket;
  readonly distribution: Distribution;
  /** The web app's origin, the web host, or the distribution's generated address: the only origin the HTTP API's CORS configuration allows (DES-001 §9). */
  readonly origin: string;
  /** Only when the stack was built with a web app folder. */
  readonly deployment?: BucketDeployment;

  constructor(scope: Construct, id: string, props: FitnessWebHostingProps = {}) {
    super(scope, id);
    this.bucket = new Bucket(this, 'Bucket', {
      blockPublicAccess: BlockPublicAccess.BLOCK_ALL,
      objectOwnership: ObjectOwnership.BUCKET_OWNER_ENFORCED,
      encryption: BucketEncryption.S3_MANAGED,
      enforceSSL: true,
    });
    const redirectHosts = props.domain?.redirectHosts ?? [];
    const viewerRequestCode =
      props.domain && redirectHosts.length > 0
        ? webViewerRequest({ hosts: redirectHosts, to: props.domain.webHost })
        : PRIVACY_NOTICE_REWRITE;
    this.distribution = new Distribution(this, 'Distribution', {
      defaultBehavior: {
        origin: S3BucketOrigin.withOriginAccessControl(this.bucket),
        viewerProtocolPolicy: ViewerProtocolPolicy.REDIRECT_TO_HTTPS,
        // ARCH-007 D-8: one set of security headers for every file.
        responseHeadersPolicy: securityHeadersPolicy(this, 'SecurityHeaders', {
          scriptHashes: inlineScriptHashes(INLINE_SCRIPT_FILES),
          connectOrigins: props.connectOrigins ?? [],
        }),
        functionAssociations: [
          {
            eventType: FunctionEventType.VIEWER_REQUEST,
            function: new CloudFrontFunction(this, 'PrivacyNoticeRewrite', {
              code: FunctionCode.fromInline(viewerRequestCode),
              runtime: FunctionRuntime.JS_2_0,
            }),
          },
        ],
      },
      defaultRootObject: 'index.html',
      domainNames: props.domain && [props.domain.webHost, ...redirectHosts],
      certificate: props.domain?.certificate,
    });
    this.origin = `https://${props.domain?.webHost ?? this.distribution.distributionDomainName}`;

    if (props.domain) {
      const zone = domainHostedZone(this);
      const target = RecordTarget.fromAlias(new CloudFrontTarget(this.distribution));
      new ARecord(this, 'AliasA', { zone, recordName: props.domain.webHost, target });
      new AaaaRecord(this, 'AliasAaaa', { zone, recordName: props.domain.webHost, target });
      redirectHosts.forEach((host, index) => {
        new ARecord(this, `RedirectAliasA${index}`, { zone, recordName: host, target });
        new AaaaRecord(this, `RedirectAliasAaaa${index}`, { zone, recordName: host, target });
      });
    }

    if (props.webAppDir !== undefined) {
      this.deployment = new BucketDeployment(this, 'WebApp', {
        // One deployment for both: a deployment removes the objects that are not in its sources.
        sources: [Source.asset(props.webAppDir), Source.asset(PRIVACY_NOTICE_DIR), Source.asset(SIGN_IN_START_DIR),
          Source.asset(ABOUT_DIR, { exclude: ['*.md'] })],
        destinationBucket: this.bucket,
        distribution: this.distribution,
        distributionPaths: ['/*'],
        // index.html, app.js, privacy.html and about.html keep their names between builds, so browsers check for a newer copy on every visit.
        cacheControl: [CacheControl.noCache()],
      });
    }
  }
}
