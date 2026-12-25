import { Stack, StackProps } from 'aws-cdk-lib';
import { ICertificate } from 'aws-cdk-lib/aws-certificatemanager';
import { Construct } from 'constructs';
import { EnvironmentName } from '../config';
import { EdgeCertificate } from './edge-certificate';

export interface EdgeStackProps extends StackProps {
  readonly environmentName: EnvironmentName;
}

/**
 * `fitness-<env>-edge` in us-east-1 (ARCH-003 D-2, exception to CON/P-8): the CloudFront certificates (web and sign-in address) and nothing else.
 * It holds no data store and no user data. The environment stack uses the certificate through a cross-region reference.
 */
export class EdgeStack extends Stack {
  readonly certificate: ICertificate;
  /** The sign-in address's certificate (ARCH-004 D-2), used by the environment stack's Cognito domain (TASK-3). */
  readonly authCertificate: ICertificate;

  constructor(scope: Construct, id: string, props: EdgeStackProps) {
    super(scope, id, { ...props, crossRegionReferences: true });
    const edge = new EdgeCertificate(this, 'EdgeCertificate', { environmentName: props.environmentName });
    this.certificate = edge.certificate;
    this.authCertificate = edge.authCertificate;
  }
}
