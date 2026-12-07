# Observability and cost (COMP-10)

| File | What |
|---|---|
| `fitness-observability.ts` | Per environment: two alarms, the availability dashboard and the API access log. `LogRetentionAspect` adds it to the dev and prod stacks. |
| `log-retention.ts` | 14-day retention on every log group (the period is in `retention-period.ts`). |
| `budget-stack.ts` | The account's monthly budget alert. |

## Alarms
| Alarm | Fires when |
|---|---|
| `fitness-<env>-api-5xx-rate` | more than 0.5% of requests in 5 minutes answered 5xx |
| `fitness-<env>-api-latency` | p95 latency above 500 ms for 15 minutes |

Both notify the environment's alarm topic ("Fitness tracker `<env>` alarms"). After the first deployment, subscribe your
email to it in the SNS console (eu-central-1) and confirm the subscription. No address goes into the repository.

There is no alarm on Cognito email delivery errors (DES-001 §13). It would read a log Cognito writes, which may hold email
addresses, so it was removed (PLAN-001 Q-TASK-34-5).

## Availability (SPEC-001/NFR-5, reviewed monthly)
Open the CloudWatch dashboard `fitness-<env>-availability` and set the time range to the month. Availability is the share of API
requests not answered with 5xx. Requests that never reach API Gateway are not counted.

## Logs (SPEC-001/NFR-8)
- The API function writes one JSON line per request: request id, user id, operation, status.
- `/aws/vendedlogs/fitness-<env>/api-access` has one line per request that reaches the API, including 5xx answers the function
  could not log (timeout, throttling). Find both by `requestId`.

## Trigger each alarm once in dev
Run with your own AWS credentials, in eu-central-1. Check that each notification arrives. This tests the alarm and its
notification, not the metric; the alarm returns to OK by itself.
```bash
for alarm in fitness-dev-api-5xx-rate fitness-dev-api-latency; do
  aws cloudwatch set-alarm-state --region eu-central-1 --alarm-name "$alarm" --state-value ALARM --state-reason "Manual test"
done
```
