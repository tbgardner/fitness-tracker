# Observability and cost (COMP-10)

| File | What |
|---|---|
| `fitness-observability.ts` | Per environment: three alarms, the availability dashboard, the API access log and the Cognito email-error log. `LogRetentionAspect` adds it to the dev and prod stacks. |
| `log-retention.ts` | 14-day retention on every log group (the period is in `retention-period.ts`). |
| `budget-stack.ts` | The account's monthly budget alert. |

## Alarms
| Alarm | Fires when |
|---|---|
| `fitness-<env>-api-5xx-rate` | more than 0.5% of requests in 5 minutes answered 5xx |
| `fitness-<env>-api-latency` | p95 latency above 500 ms for 15 minutes |
| `fitness-<env>-email-delivery-errors` | Cognito logs an email it could not deliver |

All three notify the environment's alarm topic ("Fitness tracker `<env>` alarms"). After the first deployment, subscribe your
email to it in the SNS console (eu-central-1) and confirm the subscription. No address goes into the repository.

## Availability (SPEC-001/NFR-5, reviewed monthly)
Open the CloudWatch dashboard `fitness-<env>-availability` and set the time range to the month. Availability is the share of API
requests not answered with 5xx. Requests that never reach API Gateway are not counted.

## Logs (SPEC-001/NFR-8)
- The API function writes one JSON line per request: request id, user id, operation, status.
- `/aws/vendedlogs/fitness-<env>/api-access` has one line per request that reaches the API, including 5xx answers the function
  could not log (timeout, throttling). Find both by `requestId`.
- `/aws/vendedlogs/fitness-<env>/email-errors` has Cognito's email delivery errors. Email addresses are masked when read, but still stored
  for 14 days; anyone with `logs:Unmask` can see them. Check the first real entry for an address.

## Trigger each alarm once in dev
Run with your own AWS credentials, in eu-central-1. Check that each notification arrives.

The 5xx and latency alarms (this tests the alarm and its notification, not the metric; the alarm returns to OK by itself):
```bash
for alarm in fitness-dev-api-5xx-rate fitness-dev-api-latency; do
  aws cloudwatch set-alarm-state --region eu-central-1 --alarm-name "$alarm" --state-value ALARM --state-reason "Manual test"
done
```

The email alarm (dev sends no email through Cognito, so a test event stands in; this tests log, metric, alarm and notification):
```bash
group=/aws/vendedlogs/fitness-dev/email-errors
aws logs create-log-stream --region eu-central-1 --log-group-name "$group" --log-stream-name manual-test
aws logs put-log-events --region eu-central-1 --log-group-name "$group" --log-stream-name manual-test \
  --log-events "timestamp=$(($(date +%s) * 1000)),message=manual-test"
```
