# ticket-qr-function

Generates the QR code image of every ticket. It is a **FaaS-style function packaged as a small Spring Boot process**
(see [ADR-004](../../docs/adr/ADR-004-qr-as-function.md)).

```
TicketsIssued (RabbitMQ, eventhub.integration)
      │  one message = one invocation
      ▼
 for each ticket: ZXing → PNG ──► MinIO bucket `tickets`, key `tickets/{code}.png` (S3 API, AWS SDK v2)
```

## Why a function and not a service

| FaaS trait | How it applies here |
|---|---|
| **Event-triggered** | Runs only because a `TicketsIssued` message arrived; nothing polls it, there is no API to call. |
| **Stateless** | No database, no local state, no session. All input is in the message, all output is an object in MinIO. |
| **Single purpose, no business rule** | Ticket codes are created by `booking-order-service`; this code only renders an image of an existing code. |
| **Idempotent / safe to replay** | The key is derived from the ticket code and the PNG is deterministic, so a redelivery overwrites the same object with the same bytes. |
| **Scales on demand, independently** | Replicas are interchangeable competing consumers of one queue; add replicas when the queue grows, scale to zero when idle. |
| **Portable to a real FaaS** | The whole body is `GenerateTicketQrCodes.apply(List<TicketRef>)` – a pure function over the message. Moving to AWS Lambda / Knative / OpenFaaS only means replacing the `@RabbitListener` trigger. |

The container still exposes `/actuator/health` and `/actuator/prometheus` on port `8086` (health checks, metrics); it
serves no business endpoint.

## Contract

Consumes `TicketsIssued` from the durable queue `ticket-qr-function.tickets-issued`
(bound to `eventhub.integration` with `tickets.issued`, `ticket.issued` and `TicketsIssued`).

* Contract shape: `tickets: [{ ticketId, ticketTypeId, qrObjectKey }]` – the image is stored at `qrObjectKey`
  (`tickets/{code}.png`) and the QR encodes the code taken from the key (or from an explicit `code`).
* Booking domain shape: `ticketCodes: ["…"]` – stored at `tickets/{code}.png`.
* Codes and keys are validated (`[A-Za-z0-9._-]`, prefix `tickets/`, suffix `.png`) before being used as object keys.

Failures: malformed messages go straight to `ticket-qr-function.tickets-issued.dlq`; storage outages are retried with
backoff (8 attempts) and then dead-lettered.

## Configuration

| Variable | Default |
|---|---|
| `SPRING_RABBITMQ_HOST/PORT/USERNAME/PASSWORD` | `localhost` / `5672` / `eventhub` / `eventhub` |
| `MINIO_ENDPOINT` | `http://localhost:9000` |
| `MINIO_ACCESS_KEY` / `MINIO_SECRET_KEY` | `minioadmin` / `minioadmin` |
| `MINIO_BUCKET` | `tickets` (created at startup if missing) |
| `SERVER_PORT` | `8086` (actuator only) |
