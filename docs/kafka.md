# Kafka event streaming

employee-service publishes an event to Kafka whenever an employee is created,
updated or deleted. attendance-service reads these events, keeps a small local
copy of each employee, and rejects new attendance for deleted employees (409).

RabbitMQ is separate and only handles the welcome notification.

```
employee-service --> employee.events --> attendance-service --> employee_snapshot
                                              |
                                              +--> employee.events.dlt (bad events)
```

## Running locally

```
docker compose up -d      # start Kafka on localhost:9092
docker compose down       # stop it, data is kept
docker compose down -v    # stop it and delete all events
```

Set `KAFKA_BOOTSTRAP_SERVERS` to use a different broker. RabbitMQ is not part
of `docker-compose.yml` and must be started separately.

The automated tests use an in-memory Kafka broker and do not need Docker.

## Event format

Topic `employee.events`, 3 partitions. The key is the employee ID, so events of
one employee stay in order.

```json
{
  "eventId": "0b9c6a0e-7a4c-4f0e-9d53-0d7c1f0a2b11",
  "eventType": "CREATED",
  "employeeId": 7,
  "name": "Asha",
  "department": "IT",
  "occurredAt": "2026-12-24T10:00:00Z"
}
```

`eventType` is `CREATED`, `UPDATED` or `DELETED`. Salary and email are left out
on purpose, because every consumer of the topic can read the event.

## Error handling

- Unreadable or incomplete events go straight to `employee.events.dlt`.
- Other failures are retried twice, one second apart, then go there too.
- Repeated events change nothing, and older events are ignored.

## Known limitations

1. **Events are lost while Kafka is down.** The employee change is saved and the
   failure is logged, but the event is not sent again. An outbox table would
   fix this.
2. **Employee changes are slower while Kafka is down.** Each one waits up to
   3 seconds (`max.block.ms`). Services also take longer to start.
3. **Older employees have no local copy.** Employees created before Kafka was
   added are unknown to attendance-service until they are updated or deleted,
   so their attendance is still accepted.
4. **There is a short delay.** Attendance can still be accepted for a moment
   after an employee is deleted.
5. **A longer database outage in attendance-service sends good events to the
   dead-letter topic**, because there are only two retries.
6. **The dead-letter topic is not monitored**, and events in it are not
   processed again automatically.
7. **Events are not kept forever.** Kafka deletes them after 7 days by default,
   so a new consumer cannot rebuild the full history.
8. **Local setup only.** There is one broker, without login or encryption.
