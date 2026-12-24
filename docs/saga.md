# Employee onboarding Saga

Onboarding needs changes in several services, each with its own database. One
database transaction cannot cover them all. A Saga splits the work into small
local transactions and, if a later step fails, undoes the earlier ones.

## Orchestration

`OnboardingService` in employee-service is the coordinator. It knows the current
step, sends the next command and decides what to undo. The alternative,
choreography, lets services react to each other's events. With four services the
flow would be spread over all of them, and no single place would know the state.

## Flow

```
POST /api/employees/onboarding
   |
   v
employee-service   employee = PENDING               saga = PAYROLL_PENDING
   |  CREATE
   v
payroll-service    creates the payroll              saga = ATTENDANCE_PENDING
   |
   v
attendance-service registers the employee           saga = COMPLETED
   |                                                employee = ACTIVE
   v
notification-service sends the welcome message
```

| Failure | What happens |
|---|---|
| Payroll rejects (salary is zero) | Nothing to undo. Employee `REJECTED`, saga `FAILED` |
| Attendance rejects (joining date on a weekend) | saga `COMPENSATING`, payroll is deleted, then employee `REJECTED`, saga `FAILED` |
| A service or broker is down | The saga waits and continues after recovery |

The welcome message is the last step on purpose, because it cannot be undone.

## API

```
POST /api/employees/onboarding
{"name":"Asha","email":"asha@example.com","salary":500,"department":"IT","joiningDate":"2027-01-04"}

202 {"onboardingId":"...","employeeId":7,"status":"PAYROLL_PENDING",...}

GET /api/employees/onboarding/{onboardingId}
```

Both need the token of an ADMIN or HR user, see [security.md](security.md).

`POST /api/employees` still creates an active employee directly, without a Saga.

An employee cannot be changed or deleted while `PENDING`, and cannot be changed
when `REJECTED`. The email of a rejected employee can be used again.

## Messages

| Kafka topic | From | To |
|---|---|---|
| `onboarding.payroll.commands` | employee-service | payroll-service |
| `onboarding.attendance.commands` | employee-service | attendance-service |
| `onboarding.replies` | both | employee-service |

The welcome message uses the existing RabbitMQ queue, and `employee.events`
announces the employee once onboarding is completed.

## Why nothing gets lost or done twice

- **Commands** are saved in the [outbox](outbox.md) together with the saga state.
- **Replies** need no outbox. Kafka keeps a command until it was carried out
  *and* answered. If the answer fails, the command is delivered again.
- **Repeated commands:** payroll-service stores its answer in
  `processed_commands` and only repeats the answer. In attendance-service a
  repeated command changes nothing.
- **Repeated replies** no longer fit the saga status and are ignored.
- **Technical errors**, such as a database outage, are retried every 5 seconds
  without a limit. Only unreadable messages go to `<topic>.dlt`.

## Checking sagas

```sql
SELECT id, employee_id, status, failure_reason, updated_at
FROM onboardings WHERE status NOT IN ('COMPLETED', 'FAILED');
```

## Known limitations

1. **No timeout and no cancel button.** If a service stays down, the saga waits
   until it is back. Long-waiting sagas have to be found with the query above.
2. **An unreadable command or reply leaves its saga waiting.** It is moved to
   the dead-letter topic and has to be repaired by hand.
3. **Other services can briefly see unfinished work**, for example a payroll that
   is deleted a moment later.
4. **A failed welcome message does not undo the onboarding.** It is retried and
   then moved to `notification.queue.dlq`.
5. **The salary is sent to payroll-service through Kafka**, which has no login or
   encryption in the local setup.
6. **Rejected employees and `processed_commands` are never cleaned up.**
7. **Deleting an employee does not delete the payroll.** Only onboarding is a
   Saga.
