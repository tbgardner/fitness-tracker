import { Distribution, ViewerProtocolPolicy } from 'aws-cdk-lib/aws-cloudfront';
import { S3BucketOrigin } from 'aws-cdk-lib/aws-cloudfront-origins';
import { BlockPublicAccess, Bucket, BucketEncryption, ObjectOwnership } from 'aws-cdk-lib/aws-s3';
import { BucketDeployment, CacheControl, Source } from 'aws-cdk-lib/aws-s3-deployment';
import { Construct } from 'constructs';

export interface FitnessWebHostingProps {
  /**
   * The folder with the built web app (the wasmJs production distribution, D-2). When given, its files are uploaded to the bucket
   * and the distribution's cache is cleared. When not given, nothing is uploaded and the files already in the bucket stay.
   */
  readonly webAppDir?: string;
}

/**
 * COMP-8: the web app's static files in a private S3 bucket, served only through a CloudFront distribution at its default
 * `*.cloudfront.net` address (DES-001 §3, Q-1). CloudFront reads the bucket with origin access control; viewers get HTTPS only
 * (DES-001 §9). CloudFront serves only static files (DES-001 §8, SPEC-001/NFR-3).
 */
export class FitnessWebHosting extends Construct {
  readonly bucket: Bucket;
  readonly distribution: Distribution;
  /** The web app's origin, `https://<id>.cloudfront.net`: the only origin the HTTP API's CORS configuration allows (DES-001 §9). */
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
      },
      defaultRootObject: 'index.html',
    });
    this.origin = `https://${this.distribution.distributionDomainName}`;

    if (props.webAppDir !== undefined) {
      this.deployment = new BucketDeployment(this, 'WebApp', {
        sources: [Source.asset(props.webAppDir)],
        destinationBucket: this.bucket,
        distribution: this.distribution,
        distributionPaths: ['/*'],
        // index.html and app.js keep their names between builds, so browsers check for a newer copy on every visit.
        cacheControl: [CacheControl.noCache()],
      });
    }
  }
}
