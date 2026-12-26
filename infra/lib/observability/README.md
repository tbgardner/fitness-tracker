# Observability and cost (COMP-10)

| File | What |
|---|---|
| `fitness-observability.ts` | Per environment: four alarms (five: prod adds the mail forwarder's, dev the stand-in's cap), the availability dashboard and the API access log. `LogRetentionAspect` adds it to the dev and prod stacks. |
| `log-retention.ts` | 14-day retention on every log group (the period is in `retention-period.ts`); a function without a log group gets one. |
| `retention-review.sh` | Checks a deployed environment's retention, and its logs for a deleted account's data. |
| `budget-stack.ts` | The account's cost alerts: monthly and daily budgets, and anomaly detection per service. The budgets have no cost filter, so the domain's registrar, Route 53 and SES charges count towards them (CP-003/US-5.AC-3). |

## Alarms
| Alarm | Fires when |
|---|---|
| `fitness-<env>-api-5xx-rate` | over 0.5% of requests, and at least 3, answered 5xx in 15 minutes |
| `fitness-<env>-api-latency` | p95 latency above 500 ms in three 5-minute periods in a row; a period with under 20 requests never counts |
| `fitness-<env>-account-deletion-failed` | a message is in the queue `fitness-account-deletion-failed-<env>`: a deletion failed after Lambda's retries |
| `fitness-<env>-account-deletion-start-failed` | any `AccountDeletionStartFailed` (namespace `Fitness`): the API function couldn't start a deletion |
| `fitness-prod-mail-forwarder-errors` | prod only: any error of the contact address forwarder in 5 minutes. The message stays in its bucket 14 days: run it again as `infra/README.md` says |
| `fitness-dev-test-provider-cap-reached` | dev only: the stand-in provider refused a sign-in because the month's cap of billed test users (45) is reached (ARCH-004 D-8). A metric filter on its log counts the line `test provider: cap reached`. Test runs that sign in through it fail until next month |

For both deletion alarms, rerun the deletion by hand: `infra/lib/service/README.md`.

Missing data never fires an alarm.

Both notify the environment's alarm topic ("Fitness tracker `<env>` alarms"). After the first deployment, subscribe your
email to it in the SNS console (eu-central-1) and confirm the subscription. No address goes into the repository.

There is no alarm on Cognito email delivery errors (DES-001 §13). It would read a log Cognito writes, which may hold email
addresses, so it was removed. v1 accepts the risk that a used-up daily sending limit goes unnoticed until a user reports it
(PLAN-001 Q-TASK-34-5, Q-TASK-34-7; D-13 in DES-001's next version).

## Cost alerts (SPEC-001/NFR-4)
All are for the whole AWS account and go to the topic "Fitness tracker budget alert". Billing data can be a day late.

| Alert | Fires when |
|---|---|
| `fitness-account-monthly` | the month's actual cost passes $8, then $10, or its forecast passes $10. The actual alerts fire once a month. |
| `fitness-account-daily` | a day costs over $1 before tax. It can fire again every day. |
| `fitness-account-anomalies` | a service costs at least $1 more than expected. A service new to the account needs 10 days of history first. |

Subscribe your email to the topic by hand, as for the alarms, and confirm it. Check that the subscription isn't pending or missing:
```bash
topic=$(aws cloudformation describe-stack-resources --region eu-central-1 --stack-name fitness-account --output text \
  --query "StackResources[?ResourceType=='AWS::SNS::Topic'].PhysicalResourceId")
aws sns list-subscriptions-by-topic --region eu-central-1 --topic-arn "$topic" --output text --query 'Subscriptions[].[Protocol,SubscriptionArn]'
```
Treat an alert as an incident: find the service in Cost Explorer and fix the cause through the fast lane. The next feedback report
(`FBK`) lists it.

## Availability (SPEC-001/NFR-5, reviewed monthly)
Open the CloudWatch dashboard `fitness-<env>-availability` and set the time range to the month. Availability is the share of API
requests not answered with 5xx. Requests that never reach API Gateway are not counted.

## Logs (SPEC-001/NFR-8)
- The API function writes one JSON line per request: request id, user id, operation, status.
- `/aws/vendedlogs/fitness-<env>/api-access` has one line per request that reaches the API, including 5xx answers the function
  could not log (timeout, throttling): request id, route, status, latency, integration error and the user's `sub`. No IP
  address, user agent or query string. Find both logs by `requestId`.

## Review retention after a deleted account (SPEC-001/US-3.AC-3, NFR-8)
1. In the dev web app, sign up with a new `@example.com` address (its code is in `fitness-test-codes-dev`). Add a custom
   exercise with a name used nowhere else, such as `Review-7431 press`, and delete the account in "Profile".
2. Wait 15 minutes for the logs and the CloudTrail event history. Then run, with your own AWS credentials:
```bash
infra/lib/observability/retention-review.sh dev   # asks for the address and the exercise name
```
It only reads. It fails if a table's backup window is over 28 days, if a log group keeps logs over 14 days, or if a log or the
Cognito events of the last day hold the address, the exercise name, any `@` or a workout field. It also fails if the logs it
reads have no `deleteAccount` line, or there are no Cognito events: then it has checked nothing. It prints counts, not log lines.
For the Cognito events it looks for the address only.

CloudTrail's event history keeps those events, with the user's id, for 90 days and can't be shortened (see
PLAN-001/TASK-39, Q-TASK-39-4).

A `/aws/lambda/fitness-<env>-CustomCDKBucketDeployment…` group that never expires is left from deployments before the upload
got its own log group. It holds no user data; delete it by hand.

## Test the alarms in dev, once
Run with your own AWS credentials, in eu-central-1.

### 1. Notification of every alarm
Each notification should arrive; each alarm returns to OK by itself.
```bash
for alarm in fitness-dev-api-5xx-rate fitness-dev-api-latency; do
  aws cloudwatch set-alarm-state --region eu-central-1 --alarm-name "$alarm" --state-value ALARM --state-reason "Manual test"
done
```

### 2. A real 5xx
Dev only. While the switch is on, every request that reads the table fails, so don't run this during a deployment or the
acceptance tests. First sign up at the dev web app with an `@example.com` address (its code is in the table
`fitness-test-codes-dev`), and copy the access token from the `Authorization` header in the browser's network tab.
```bash
role=$(aws cloudformation describe-stack-resources --region eu-central-1 --stack-name fitness-dev --output text \
  --query "StackResources[?ResourceType=='AWS::IAM::Role' && starts_with(LogicalResourceId, 'ApiServiceFunctionServiceRole')].PhysicalResourceId")
account=$(aws sts get-caller-identity --query Account --output text)
policy="arn:aws:iam::$account:policy/fitness-dev-force-server-error"
api=$(aws cloudformation describe-stacks --region eu-central-1 --stack-name fitness-dev --output text \
  --query "Stacks[0].Outputs[?OutputKey=='ApiUrl'].OutputValue")
read -rs TOKEN   # paste the access token; it is not shown or kept in the shell history

aws iam attach-role-policy --role-name "$role" --policy-arn "$policy"
sleep 60   # IAM takes a moment
for i in 1 2 3 4 5; do curl -s -o /dev/null -w '%{http_code}\n' -H "Authorization: Bearer $TOKEN" "$api/exercises"; done
aws iam detach-role-policy --role-name "$role" --policy-arn "$policy"   # always, also if a step failed
unset TOKEN
```
At least three answers must be 500. The 5xx alarm should fire within about 15 minutes, if they are over 0.5% of the requests in
that time. Check that both logs have the failed requests with request id and user id, and no token.

The latency alarm has no real test; a CDK test checks its metric, statistic and threshold.
