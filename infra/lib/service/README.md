# API service (COMP-6)

| File                           | What                                                              |
| ------------------------------ | ----------------------------------------------------------------- |
| `api-function.ts`              | The one API function with its router.                             |
| `api-routes.ts`                | The HTTP API's routes to it.                                      |
| `account-deletion-function.ts` | The account-deletion function, and the queue for its failed runs. |

## Account-deletion function: failed deletions and the manual rerun (DES-001 §9, SPEC-001/US-3.AC-3)

The API function starts the deletion function asynchronously. Two things can go wrong; each rings an alarm
(`fitness-<env>-account-deletion-failed`, `fitness-<env>-account-deletion-start-failed`, see `../observability/README.md`).
The user is already disabled in both cases, so nobody can log in, but the data is still there. Rerun within 14 days: the queue
keeps its message that long, and SPEC-001/US-3.AC-3 allows 30.

**A) A run failed after Lambda's retries.** Its event is in the SQS queue `fitness-account-deletion-failed-<env>`, wrapped by
Lambda. The event is in `requestPayload`: `{"userId": "...", "username": "..."}`.

1. Read the message (do not delete it yet):
   `aws sqs receive-message --queue-url <url> --visibility-timeout 600 --region eu-central-1` (`<url>` from
   `aws sqs get-queue-url --queue-name fitness-account-deletion-failed-<env>`). While you hold the message it is hidden, so the
   alarm returns to OK; it fires again after the 10 minutes if you don't delete the message.
2. Find why it failed in the deletion function's log group (search for the `userId`).

**B) The start failed.** The API answered 500. The API function's log has a line with `"AccountDeletionStartFailed":1`, the
`userId` and the `username`. Search the API function's log group for `AccountDeletionStartFailed`.
(The user can also repeat the request in the app: a disabled account that still exists answers 202 and starts the run again.)

**Rerun.** Invoke the function again with the event, using the alias `live`:

```bash
aws lambda invoke --region eu-central-1 --function-name <deletion function name>:live \
  --cli-binary-format raw-in-base64-out --payload '{"userId":"<userId>","username":"<username>"}' /dev/stdout
```

`<deletion function name>` is the function `AccountDeletionFunction` of the stack (`aws lambda list-functions`). A response without
`FunctionError` means the user's data and account are deleted. The function is idempotent, so repeating it is safe.
Then delete the queue message (A): `aws sqs delete-message --queue-url <url> --receipt-handle <handle>`. The alarm returns to OK
when the queue is empty; the start-failed alarm when five minutes pass without a new failure.

The `userId` and `username` are personal data: don't paste them into tickets or chats.
