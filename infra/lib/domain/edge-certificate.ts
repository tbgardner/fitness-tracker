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
  /** ARCH-004 D-2: the sign-in address's certificate, with `authHost` as its main name (Cognito requires it). */
  readonly authCertificate: ICertificate;

  constructor(scope: Construct, id: string, props: { environmentName: EnvironmentName }) {
    super(scope, id);
    const { webHost, redirectHosts, authHost } = ADDRESSES[props.environmentName];
    const zone = domainHostedZone(this);
    this.certificate = new Certificate(this, 'Certificate', {
      domainName: webHost,
      subjectAlternativeNames: redirectHosts.length > 0 ? [...redirectHosts] : undefined,
      validation: CertificateValidation.fromDns(zone),
    });
    this.authCertificate = new Certificate(this, 'AuthCertificate', {
      domainName: authHost,
      validation: CertificateValidation.fromDns(zone),
    });
  }
}
