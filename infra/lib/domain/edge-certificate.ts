import { Certificate, CertificateValidation, ICertificate } from 'aws-cdk-lib/aws-certificatemanager';
import { Construct } from 'constructs';
import { EnvironmentName, ADDRESSES } from '../config';
import { domainHostedZone } from './hosted-zone';

/**
 * The CloudFront certificate of one environment (ARCH-003 D-2), DNS-validated through the hosted zone: the web host, and in
 * prod also the redirect hosts (`www`). Must be in us-east-1, so it is built in the edge stack.
 */
export class EdgeCertificate extends Construct {
  readonly certificate: ICertificate;

  constructor(scope: Construct, id: string, props: { environmentName: EnvironmentName }) {
    super(scope, id);
    const { webHost, redirectHosts } = ADDRESSES[props.environmentName];
    this.certificate = new Certificate(this, 'Certificate', {
      domainName: webHost,
      subjectAlternativeNames: redirectHosts.length > 0 ? [...redirectHosts] : undefined,
      validation: CertificateValidation.fromDns(domainHostedZone(this)),
    });
  }
}
