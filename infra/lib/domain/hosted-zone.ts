import { IHostedZone, PublicHostedZone } from 'aws-cdk-lib/aws-route53';
import { Construct } from 'constructs';
import { DOMAIN, HOSTED_ZONE_ID } from '../config';

/** The reference to the hosted zone of the domain (ARCH-003 D-1). Never creates or deletes the zone. */
export function domainHostedZone(scope: Construct, id = 'HostedZone'): IHostedZone {
  return PublicHostedZone.fromHostedZoneAttributes(scope, id, { hostedZoneId: HOSTED_ZONE_ID, zoneName: DOMAIN });
}
