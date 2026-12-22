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
import { BucketDeployment, CacheControl, Source } from 'aws-cdk-lib/aws-s3-deployment';
import { Construct } from 'constructs';

/** The folder with the privacy notice page, `privacy.html`; every file in it is published next to the web app. */
export const PRIVACY_NOTICE_DIR = path.join(__dirname, '../../../web/privacy');

/**
 * The CloudFront function that serves the privacy notice at `/privacy` (with or without a trailing slash): the private bucket has
 * no index documents, so the address is rewritten to the page's object key before the request reaches it.
 */
export const PRIVACY_NOTICE_REWRITE = `function handler(event) {
  var request = event.request;
  if (request.uri === '/privacy' || request.uri === '/privacy/') {
    request.uri = '/privacy.html';
  }
  return request;
}`;

export interface FitnessWebHostingProps {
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
  readonly domain?: { readonly webHost: string; readonly certificate: ICertificate };
}

/**
 * COMP-8: the web app's static files in a private S3 bucket, served only through a CloudFront distribution at its default
 * generated distribution address (DES-001 §3, Q-1). CloudFront reads the bucket with origin access control; viewers get HTTPS only
 * (DES-001 §9). CloudFront serves only static files (DES-001 §8, SPEC-001/NFR-3). The privacy notice is at `/privacy`, the
 * privacy-policy URL the app stores require (DES-001 §3, D-10).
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
    this.distribution = new Distribution(this, 'Distribution', {
      defaultBehavior: {
        origin: S3BucketOrigin.withOriginAccessControl(this.bucket),
        viewerProtocolPolicy: ViewerProtocolPolicy.REDIRECT_TO_HTTPS,
        functionAssociations: [
          {
            eventType: FunctionEventType.VIEWER_REQUEST,
            function: new CloudFrontFunction(this, 'PrivacyNoticeRewrite', {
              code: FunctionCode.fromInline(PRIVACY_NOTICE_REWRITE),
              runtime: FunctionRuntime.JS_2_0,
            }),
          },
        ],
      },
      defaultRootObject: 'index.html',
      domainNames: props.domain && [props.domain.webHost],
      certificate: props.domain?.certificate,
    });
    this.origin = `https://${props.domain?.webHost ?? this.distribution.distributionDomainName}`;

    if (props.domain) {
      const zone = domainHostedZone(this);
      const target = RecordTarget.fromAlias(new CloudFrontTarget(this.distribution));
      new ARecord(this, 'AliasA', { zone, recordName: props.domain.webHost, target });
      new AaaaRecord(this, 'AliasAaaa', { zone, recordName: props.domain.webHost, target });
    }

    if (props.webAppDir !== undefined) {
      this.deployment = new BucketDeployment(this, 'WebApp', {
        // One deployment for both: a deployment removes the objects that are not in its sources.
        sources: [Source.asset(props.webAppDir), Source.asset(PRIVACY_NOTICE_DIR)],
        destinationBucket: this.bucket,
        distribution: this.distribution,
        distributionPaths: ['/*'],
        // index.html, app.js and privacy.html keep their names between builds, so browsers check for a newer copy on every visit.
        cacheControl: [CacheControl.noCache()],
      });
    }
  }
}
