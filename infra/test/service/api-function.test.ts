import { App, Stack } from 'aws-cdk-lib';
import { Template } from 'aws-cdk-lib/assertions';
import { Code } from 'aws-cdk-lib/aws-lambda';
import { Bucket } from 'aws-cdk-lib/aws-s3';
import { ApiFunction } from '../../lib/service/api-function';

// PLAN-001/TASK-3: the ApiFunction construct (COMP-6, DES-001 D-3, D-4, §8). TASK-28 adds it to the stacks.
describe('ApiFunction', () => {
  const stack = new Stack(new App(), 'ServiceTest', { env: { region: 'eu-central-1' } });
  const fn = new ApiFunction(stack, 'Api', { code: Code.fromBucket(Bucket.fromBucketName(stack, 'Artifacts', 'example-artifacts'), 'backend.zip'), handler: 'example.Router::handleRequest' });
  const template = Template.fromStack(stack);

  test('is one Java 21 function with SnapStart, 1,024 MB and a 10-second timeout', () => {
    template.resourceCountIs('AWS::Lambda::Function', 1);
    template.hasResourceProperties('AWS::Lambda::Function', {
      Runtime: 'java21',
      Handler: 'example.Router::handleRequest',
      MemorySize: 1024,
      Timeout: 10,
      SnapStart: { ApplyOn: 'PublishedVersions' },
    });
  });

  test('has an alias on a published version, so SnapStart applies', () => {
    template.resourceCountIs('AWS::Lambda::Version', 1);
    template.hasResourceProperties('AWS::Lambda::Alias', { Name: 'live' });
    expect(fn.alias.aliasName).toBe('live');
  });

  test('logs to its own log group with 14-day retention', () => {
    template.resourceCountIs('AWS::Logs::LogGroup', 1);
    template.hasResourceProperties('AWS::Logs::LogGroup', { RetentionInDays: 14 });
    template.hasResourceProperties('AWS::Lambda::Function', {
      LoggingConfig: { LogGroup: { Ref: stack.getLogicalId(fn.logGroup.node.defaultChild as never) } },
    });
  });
});
