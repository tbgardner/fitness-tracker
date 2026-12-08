import { RetentionDays } from 'aws-cdk-lib/aws-logs';

/** CloudWatch Logs retention: 14 days (DES-001 §8, SPEC-001/NFR-8, SPEC-001/US-3.AC-3). */
export const LOG_RETENTION = RetentionDays.TWO_WEEKS;
