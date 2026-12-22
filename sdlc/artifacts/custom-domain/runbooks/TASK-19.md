# PLAN-003/TASK-19 — runbook: the forwarding address parameter

Executor: human (Tiberiu, PM). Depends on TASK-6. Blocks the prod deploy of TASK-22.
Definition of done (PLAN-003): the parameter exists in eu-central-1 and its address is written nowhere else.

## Steps
1. In Systems Manager Parameter Store in eu-central-1, create a standard String parameter `/fiare/prod/contact-forward-to` whose value is the PM's mailbox address.
2. Do not write the address in the repository, a pull request, a log or a chat.
3. `sdlc/run confirm TASK-19`.

## Outputs
| What | Name | Where |
|---|---|---|
| Forwarding address | SSM parameter `/fiare/prod/contact-forward-to`, standard String | eu-central-1, product AWS account |
