import { Duration, RemovalPolicy, Stack } from 'aws-cdk-lib';
import { BlockPublicAccess, Bucket, BucketEncryption } from 'aws-cdk-lib/aws-s3';
import { Effect, PolicyStatement, Role, ServicePrincipal } from 'aws-cdk-lib/aws-iam';
import { Code, Function, Runtime } from 'aws-cdk-lib/aws-lambda';
import { LogGroup } from 'aws-cdk-lib/aws-logs';
import { IHostedZone, MxRecord } from 'aws-cdk-lib/aws-route53';
import { CfnReceiptRule, CfnReceiptRuleSet } from 'aws-cdk-lib/aws-ses';
import { AwsCustomResource, AwsCustomResourcePolicy, PhysicalResourceId } from 'aws-cdk-lib/custom-resources';
import { Construct } from 'constructs';
import { ADDRESSES } from '../../config';
import { LOG_RETENTION } from '../../observability/log-retention';

/** The forwarder's Lambda handler in the backend module (package mailforwarder, PLAN-003/TASK-21). */
export const MAIL_FORWARDER_HANDLER = 'io.github.tbgardner.fitness.backend.mailforwarder.MailForwarderHandler::handleRequest';
/** The SSM parameter with the PM's mailbox address, written by hand (ARCH-003 §3.1). */
export const FORWARD_TO_PARAMETER = '/fiare/prod/contact-forward-to';
export const INBOUND_PREFIX = 'inbound/';
export const RECEIVED_MAIL_EXPIRY = Duration.days(14);
export const RECEIPT_RULE_SET_NAME = 'fiare-prod-inbound';
export const RECEIPT_RULE_NAME = 'contact';

export interface MailForwarderProps {
  /** The backend module's Lambda package. */
  readonly code: Code;
  readonly zone: IHostedZone;
  /** ARN of the `fiare.app` SES identity (the only identity the function may send through). */
  readonly identityArn: string;
}

/**
 * ARCH-003 D-6, §5.2, §9 (prod stack only): the MX record to SES inbound, the private bucket, the receipt rule for the contact
 * address only, the forwarder function with its narrow role, and the custom resource that makes the rule set the active one.
 * Everything is in the stack's region (CP-003/NFR-5).
 */
export class MailForwarder extends Construct {
  readonly bucket: Bucket;
  readonly function: Function;
  readonly role: Role;
  readonly logGroup: LogGroup;
  readonly ruleSet: CfnReceiptRuleSet;
  readonly rule: CfnReceiptRule;

  constructor(scope: Construct, id: string, props: MailForwarderProps) {
    super(scope, id);
    const stack = Stack.of(this);
    const contactAddress = ADDRESSES.prod.contactAddress!;

    new MxRecord(this, 'InboundMx', {
      zone: props.zone,
      values: [{ priority: 10, hostName: `inbound-smtp.${stack.region}.amazonaws.com` }],
    });

    // Mail content: private, encrypted, TLS only. Kept after a stack deletion, as it may hold unforwarded mail.
    this.bucket = new Bucket(this, 'Bucket', {
      blockPublicAccess: BlockPublicAccess.BLOCK_ALL,
      encryption: BucketEncryption.S3_MANAGED,
      enforceSSL: true,
      lifecycleRules: [{ id: 'expire-received-mail', expiration: RECEIVED_MAIL_EXPIRY }],
      removalPolicy: RemovalPolicy.RETAIN,
    });
    // SES writes under inbound/ for this account's receipt rule only.
    const ruleArn = stack.formatArn({
      service: 'ses',
      resource: 'receipt-rule-set',
      resourceName: `${RECEIPT_RULE_SET_NAME}:receipt-rule/${RECEIPT_RULE_NAME}`,
    });
    this.bucket.addToResourcePolicy(
      new PolicyStatement({
        effect: Effect.ALLOW,
        principals: [new ServicePrincipal('ses.amazonaws.com')],
        actions: ['s3:PutObject'],
        resources: [this.bucket.arnForObjects(`${INBOUND_PREFIX}*`)],
        conditions: { StringEquals: { 'aws:SourceAccount': stack.account, 'aws:SourceArn': ruleArn } },
      }),
    );

    this.logGroup = new LogGroup(this, 'LogGroup', { retention: LOG_RETENTION, removalPolicy: RemovalPolicy.DESTROY });
    // No managed policies: read and delete inbound/*, read the one parameter, send through the identity, write its logs (§9).
    this.role = new Role(this, 'Role', {
      assumedBy: new ServicePrincipal('lambda.amazonaws.com'),
      description: 'Mail forwarder: inbound/* of its bucket, one parameter, the fiare.app identity, its own logs',
    });
    this.logGroup.grantWrite(this.role);
    this.role.addToPolicy(
      new PolicyStatement({
        actions: ['s3:GetObject', 's3:DeleteObject'],
        resources: [this.bucket.arnForObjects(`${INBOUND_PREFIX}*`)],
      }),
    );
    this.role.addToPolicy(
      new PolicyStatement({
        actions: ['ssm:GetParameter'],
        resources: [stack.formatArn({ service: 'ssm', resource: 'parameter', resourceName: FORWARD_TO_PARAMETER.slice(1) })],
      }),
    );
    this.role.addToPolicy(new PolicyStatement({ actions: ['ses:SendEmail', 'ses:SendRawEmail'], resources: [props.identityArn] }));

    this.function = new Function(this, 'Function', {
      runtime: Runtime.JAVA_21,
      code: props.code,
      handler: MAIL_FORWARDER_HANDLER,
      memorySize: 512,
      timeout: Duration.seconds(30),
      role: this.role,
      logGroup: this.logGroup,
      // No address in the environment: the contact address is a constant of the mailforwarder package.
      environment: { MAIL_BUCKET: this.bucket.bucketName },
    });
    this.function.addPermission('InvokeBySes', {
      principal: new ServicePrincipal('ses.amazonaws.com'),
      sourceAccount: stack.account,
      sourceArn: ruleArn,
    });

    this.ruleSet = new CfnReceiptRuleSet(this, 'RuleSet', { ruleSetName: RECEIPT_RULE_SET_NAME });
    this.rule = new CfnReceiptRule(this, 'Rule', {
      ruleSetName: this.ruleSet.ref,
      rule: {
        name: RECEIPT_RULE_NAME,
        enabled: true,
        recipients: [contactAddress],
        scanEnabled: true,
        tlsPolicy: 'Optional',
        actions: [
          { s3Action: { bucketName: this.bucket.bucketName, objectKeyPrefix: INBOUND_PREFIX } },
          { lambdaAction: { functionArn: this.function.functionArn, invocationType: 'Event' } },
        ],
      },
    });
    // The rule needs the bucket policy and the invoke permission first, or SES refuses to create it.
    this.rule.node.addDependency(this.bucket.policy!, this.function);

    // SES allows one active rule set per region; this makes ours the one (D-6). Deleting the stack deactivates it.
    const active = new AwsCustomResource(this, 'ActivateRuleSet', {
      onCreate: {
        service: 'SES',
        action: 'setActiveReceiptRuleSet',
        parameters: { RuleSetName: RECEIPT_RULE_SET_NAME },
        physicalResourceId: PhysicalResourceId.of(`active-${RECEIPT_RULE_SET_NAME}`),
      },
      onUpdate: {
        service: 'SES',
        action: 'setActiveReceiptRuleSet',
        parameters: { RuleSetName: RECEIPT_RULE_SET_NAME },
        physicalResourceId: PhysicalResourceId.of(`active-${RECEIPT_RULE_SET_NAME}`),
      },
      onDelete: { service: 'SES', action: 'setActiveReceiptRuleSet', parameters: {} },
      policy: AwsCustomResourcePolicy.fromStatements([
        new PolicyStatement({ actions: ['ses:SetActiveReceiptRuleSet'], resources: ['*'] }),
      ]),
      installLatestAwsSdk: false,
    });
    active.node.addDependency(this.rule);
  }
}
