import { Stack, StackProps } from 'aws-cdk-lib';
import { ICertificate } from 'aws-cdk-lib/aws-certificatemanager';
import { Construct } from 'constructs';
import { EnvironmentName } from '../config';
import { EdgeCertificate } from './edge-certificate';

export interface EdgeStackProps extends StackProps {
  readonly environmentName: EnvironmentName;
}

/**
 * `fitness-<env>-edge` in us-east-1 (ARCH-003 D-2, exception to CON/P-8): the CloudFront certificate and nothing else.
 * It holds no data store and no user data. The environment stack uses the certificate through a cross-region reference.
 */
export class EdgeStack extends Stack {
  readonly certificate: ICertificate;

  constructor(scope: Construct, id: string, props: EdgeStackProps) {
    super(scope, id, { ...props, crossRegionReferences: true });
    this.certificate = new EdgeCertificate(this, 'EdgeCertificate', { environmentName: props.environmentName }).certificate;
  }
}
