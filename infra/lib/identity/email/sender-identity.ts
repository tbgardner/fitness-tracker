import { Stack } from 'aws-cdk-lib';
import { DkimIdentity, EasyDkimSigningKeyLength, EmailIdentity, Identity } from 'aws-cdk-lib/aws-ses';
import { CfnRecordSet, IHostedZone, MxRecord, TxtRecord } from 'aws-cdk-lib/aws-route53';
import { Construct } from 'constructs';
import { DOMAIN } from '../../config';

/** The custom MAIL FROM subdomain (ARCH-003 D-7). */
export const MAIL_FROM_DOMAIN = `mail.${DOMAIN}`;

export interface SenderIdentityProps {
  readonly zone: IHostedZone;
}

/**
 * ARCH-003 D-7 (prod stack only): the SES identity of the domain and its sender authentication records.
 * Easy DKIM (2048-bit) with its three CNAME records; custom MAIL FROM with the SES feedback MX and SPF; `v=spf1 -all` on the
 * bare domain (only SES, through the MAIL FROM domain, sends as it); DMARC `p=quarantine` without a report address.
 */
export class SenderIdentity extends Construct {
  readonly identity: EmailIdentity;

  constructor(scope: Construct, id: string, props: SenderIdentityProps) {
    super(scope, id);
    const { zone } = props;
    this.identity = new EmailIdentity(this, 'Identity', {
      identity: Identity.domain(DOMAIN),
      dkimSigning: true,
      dkimIdentity: DkimIdentity.easyDkim(EasyDkimSigningKeyLength.RSA_2048_BIT),
      mailFromDomain: MAIL_FROM_DOMAIN,
    });

    // The three DKIM tokens are known only at deployment, so the records are made from the identity's own attributes.
    this.identity.dkimRecords.forEach((record, index) => {
      // CfnRecordSet, because the L2 record would add the zone name to a token that already ends with it.
      new CfnRecordSet(this, `Dkim${index + 1}`, {
        hostedZoneId: zone.hostedZoneId,
        name: record.name,
        type: 'CNAME',
        ttl: '1800',
        resourceRecords: [record.value],
      });
    });

    new MxRecord(this, 'MailFromMx', {
      zone,
      recordName: MAIL_FROM_DOMAIN,
      values: [{ priority: 10, hostName: `feedback-smtp.${Stack.of(this).region}.amazonses.com` }],
    });
    new TxtRecord(this, 'MailFromSpf', { zone, recordName: MAIL_FROM_DOMAIN, values: ['v=spf1 include:amazonses.com -all'] });
    new TxtRecord(this, 'DomainSpf', { zone, recordName: DOMAIN, values: ['v=spf1 -all'] });
    new TxtRecord(this, 'Dmarc', { zone, recordName: `_dmarc.${DOMAIN}`, values: ['v=DMARC1; p=quarantine'] });
  }
}
