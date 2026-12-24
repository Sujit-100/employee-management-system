# Transactional outbox

An employee change and its events must not get separated. employee-service
therefore saves both in one database transaction, and a background job sends
the events afterwards.

```
API request --> one transaction: employees + outbox_events
                                        |
                  OutboxPublisher (every second, oldest first)
                       |                                |
                  RabbitMQ                            Kafka
                       |                                |
             notification-service              attendance-service
             (processed_events)                (employee_snapshot)
```

The outbox also sends the commands of the onboarding Saga, see
[saga.md](saga.md). The column `topic` holds the Kafka topic of each event.

## How it works

1. `EmployeeService` saves the employee and calls `OutboxService`. If either
   fails, nothing is saved.
2. `OutboxPublisher` reads unsent events per broker. RabbitMQ and Kafka have
   separate jobs, so an outage of one does not delay the other.
3. An event is marked as sent (`publishedAt`) only after the broker confirms it.
4. A failed event is tried again after 1, 2, 4, 8, 16 and then every 30 seconds.
   It is never given up. Later events for the same broker wait, to keep the order.
5. Sent events are deleted after 7 days.

## Duplicates

If employee-service crashes after sending an event but before marking it, the
event is sent again. The consumers handle this:

- notification-service stores each `eventId` in `processed_events` and ignores
  an ID it already knows. It uses its own database,
  `notification_management_db`, which is created on first start.
- attendance-service ignores events older than its copy, and applying the same
  event twice changes nothing.

## Checking the outbox

```sql
SELECT id, destination, employee_id, attempts, next_attempt_at, last_error
FROM outbox_events WHERE published_at IS NULL ORDER BY id;
```

## Settings

| Property | Default | Meaning |
|---|---|---|
| `outbox.publisher.interval-ms` | 1000 | Pause between two checks |
| `outbox.publisher.enabled` | true | Turned off in tests that need no broker |

## Known limitations

1. **Events are slightly delayed**, normally by up to a second. After an outage
   it can take up to 30 seconds until the next try.
2. **One event that can never be sent blocks later events** for the same broker.
   It is logged as a warning on every try.
3. **A crash while a notification is being sent can still send it twice.** Once
   a real email provider is used, this is unavoidable without its support.
4. **Several copies of employee-service would send events more than once.** The
   consumers ignore the repeats, but the work is wasted.
5. **`processed_events` is never cleaned up.**
6. **Employees created earlier get no events** until they are changed.
7. **The MySQL user of notification-service must be allowed to create
   databases**, or `notification_management_db` has to be created by hand.
8. **notification-service needs its database.** If that is down for more than a
   few seconds, messages end up in `notification.queue.dlq`.
9. **A new `OutboxDestination` value needs a manual change in MySQL**, because
   the column is an `enum` and `ddl-auto=update` does not extend it.
