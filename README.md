# Room Reservation Service

`room-reservation-service` is the Spring Boot microservice for Marvel Hospitality that manages
room reservations across three payment modes — **cash**, **credit card**, and **bank transfer** —
including asynchronous confirmation driven by bank-transfer payment events and automatic
cancellation of bank-transfer bookings that go unpaid.

## Tech stack

- **Java 25**, **Spring Boot 4.0** (Spring MVC, Data JPA, Bean Validation, Spring for Apache Kafka)
- **H2** in-memory database (JPA / Hibernate)
- **Apache Kafka** for the event-driven bank-transfer flow
- **MapStruct** (DTO ↔ entity mapping) + **Lombok**
- **Gradle** (wrapper included); tests with **JUnit 5 + Mockito + AssertJ** (incl. an embedded-Kafka integration test)

## Functionalities

1. **Confirm a room reservation** — `POST /reservations`
   - **Cash** → confirmed immediately.
   - **Credit card** → calls the external `credit-card-payment-service`; confirms if the payment is `CONFIRMED`, otherwise the request is rejected.
   - **Bank transfer** → stored as `PENDING_PAYMENT`.
2. **Consume `bank-transfer-payment-update`** — records each payment and confirms the booking once the full amount has been received.
3. **Auto-cancel** — a scheduled sweep cancels any bank-transfer reservation still unpaid **2 days before** its start date.

---

## High-level flow

```
Client  ──POST /reservations──▶  ReservationController
                                          │
                                          ▼
                                  ReservationFacade
                                          │
                                          ▼
                                   StatusResolver        (branches by paymentMode)
                                          │
            ┌─────────────────────────────┼─────────────────────────────┐
            ▼                             ▼                             ▼
          CASH                      CREDIT_CARD                   BANK_TRANSFER
            │                             │                             │
            │                             ▼                             │
            │                 CreditCardPaymentClient                   │
            │                             │                             │
            │                             ▼  HTTPS                      │
            │                 credit-card-payment-service               │
            │                             │                             │
            │                  CONFIRMED ─┴─ REJECTED  ──▶  422         │
            │                             │                             │
            ▼                             ▼                             ▼
       CONFIRMED                     CONFIRMED                   PENDING_PAYMENT
            │                             │                             │
            └─────────────────────────────┼─────────────────────────────┘
                                          ▼
                                 ReservationCreator
                         (lock room → overlap check → insert)
                                          │
                                          ▼
                                        H2 DB
                                          │
                                          ▼
                              201  { reservationId, status }


─── Async confirmation (BANK_TRANSFER only) ────────────────────────────

Bank  ──publish──▶  Kafka  bank-transfer-payment-update
                                          │
                                          ▼
                            BankTransferPaymentConsumer
                                          │
                          ┌───────────────┴───────────────┐
                          ▼                               ▼
                     (malformed)                       (valid)
                          │                               │
                          ▼                               ▼
                         DLT                     ReservationFacade
                                                          │
                                                          ▼
                                                        H2 DB
                                                PENDING_PAYMENT ──▶ CONFIRMED
                                                   (once fully paid)


─── Scheduled auto-cancel (cron daily 01:00) ───────────────────────────

AutoCancelScheduler  ──▶  ReservationFacade  ──▶  H2 DB
                                                    │
                                                    ▼
                                          PENDING_PAYMENT ──▶ CANCELLED
                                       (startDate ≤ today + 2d, unpaid)
```

---

## Prerequisites

- **JDK 25** — the Gradle toolchain is pinned to Java 25 (`build.gradle`). Gradle must be able to find a JDK 25 installation.
- **Docker** (optional) — only needed to run the local Kafka broker and the WireMock stub for the credit-card service (`compose.yaml`).

## Build & test

```bash
./gradlew build      # compile + run the full test suite
./gradlew test       # tests only
```

## Run

Start the local infrastructure (WireMock for the credit-card service on `:9090`, Kafka on `:9092`):

```bash
docker compose up -d
```

Then start the service:

```bash
./gradlew bootRun
# or run the built jar
java -jar build/libs/room-reservation-service-0.0.1-SNAPSHOT.jar
```

Base URL: `http://localhost:8080`

The `local` profile (`application-local.yaml`) turns on SQL logging and other dev conveniences:

```bash
SPRING_PROFILES_ACTIVE=local ./gradlew bootRun
```

---

## POST `/reservations`

Creates a reservation. The request shape — and the resulting status — depends on `paymentMode`.

### Request fields

| Field             | Type   | Required                            | Notes                                            |
|-------------------|--------|-------------------------------------|--------------------------------------------------|
| `customerName`    | string | yes                                 | Must be non-blank.                               |
| `roomNumber`      | int    | yes                                 | Must be positive.                                |
| `startDate`       | date   | yes                                 | ISO `yyyy-MM-dd`. Must not be in the past.       |
| `endDate`         | date   | yes                                 | After `startDate`; duration ≤ 30 days.           |
| `roomSegment`     | enum   | yes                                 | `SMALL` \| `MEDIUM` \| `LARGE` \| `EXTRA_LARGE`. |
| `paymentMode`     | enum   | yes                                 | `CASH` \| `CREDIT_CARD` \| `BANK_TRANSFER`.      |
| `paymentReference`| string | only when `paymentMode=CREDIT_CARD` | Looked up against credit-card-payment-service.   |

### Response (`201 Created`)

```json
{
  "reservationId": "P4000001",
  "status": "CONFIRMED"
}
```

`reservationId` is an 8-char business id (`"P"` + 7 zero-padded digits). It is the same id the
customer puts in their bank-transfer payment reference — see `transactionDescription` below.

`status` values: `CONFIRMED`, `PENDING_PAYMENT`, `CANCELLED`.

### Body variations by payment mode

**CASH** — confirmed immediately.

```json
{
  "customerName": "Alice Smith",
  "roomNumber": 101,
  "startDate": "2026-06-10",
  "endDate": "2026-06-14",
  "roomSegment": "MEDIUM",
  "paymentMode": "CASH"
}
```

**CREDIT_CARD** — confirmed synchronously against credit-card-payment-service; `paymentReference` is required.
The WireMock stubs in `wiremock/mappings/` decide the upstream answer: any `paymentReference`
containing `REJ` is rejected (→ `422`), everything else is confirmed (→ `201`).

```json
{
  "customerName": "Bob Jones",
  "roomNumber": 202,
  "startDate": "2026-07-01",
  "endDate": "2026-07-05",
  "roomSegment": "LARGE",
  "paymentMode": "CREDIT_CARD",
  "paymentReference": "CC-REF-12345"
}
```

A `paymentReference` containing `REJ` is declined by the upstream service — the reservation is **not**
persisted and the API responds `422 Unprocessable Content`:

```json
{
  "customerName": "Bob Jones",
  "roomNumber": 202,
  "startDate": "2026-07-01",
  "endDate": "2026-07-05",
  "roomSegment": "LARGE",
  "paymentMode": "CREDIT_CARD",
  "paymentReference": "CC-REJ-001"
}
```

Rejected response body (`422 Unprocessable Content`, `application/problem+json`):

```json
{
  "title": "Unprocessable Content",
  "status": 422,
  "detail": "Credit-card payment rejected for paymentReference=CC-REJ-001",
  "instance": "/reservations",
  "code": "CREDIT_CARD_PAYMENT_REJECTED",
  "timestamp": "2026-06-08T10:00:00Z"
}
```

**BANK_TRANSFER** — saved as `PENDING_PAYMENT`; confirmed later by the Kafka consumer once a matching payment event arrives.

```json
{
  "customerName": "Carol Doe",
  "roomNumber": 303,
  "startDate": "2026-08-15",
  "endDate": "2026-08-20",
  "roomSegment": "EXTRA_LARGE",
  "paymentMode": "BANK_TRANSFER"
}
```

### Validations

- A room cannot be reserved for more than **30 days**.
- `endDate` must be after `startDate`; `startDate` must not be in the past.
- A room cannot be double-booked for overlapping dates (end date is exclusive — checkout day may equal the next check-in day).

### cURL

```bash
curl -X POST http://localhost:8080/reservations \
  -H "Content-Type: application/json" \
  -d '{
    "customerName": "Alice Smith",
    "roomNumber": 101,
    "startDate": "2026-06-10",
    "endDate": "2026-06-14",
    "roomSegment": "MEDIUM",
    "paymentMode": "CASH"
  }'
```

---

## Bank-transfer payment events

The bank publishes payment notifications to the Kafka topic **`bank-transfer-payment-update`**.
The consumer parses the reservation id out of the description, records the payment, and confirms
the reservation once the accrued amount covers the total due. Malformed events are validated at the
listener boundary and routed to the dead-letter topic **`bank-transfer-payment-update.DLT`**
(no retry — replaying the same bad payload can't succeed).

### Event payload

| Attribute               | Description                                                                  |
|-------------------------|------------------------------------------------------------------------------|
| `paymentId`             | Unique id of the payment.                                                     |
| `debtorAccountnumber`   | Account the payment came from (JSON key uses lowercase `n`, matching the bank).|
| `amountReceived`        | Payment amount.                                                               |
| `transactionDescription`| `"<E2E id (10 chars)> <reservationId (8 chars)>"`, e.g. `"1401541457 P4145478"`.|

### POST `/admin/publish-payment-event`

Testing/demo helper — publishes a `BankTransferPaymentEvent` to the topic so you can exercise the
consumer without a Kafka CLI. The real producer is the bank's system, not this endpoint; remove or
profile-guard it before any production-like deploy. Returns `202 Accepted`.

```bash
curl -X POST http://localhost:8080/admin/publish-payment-event \
  -H "Content-Type: application/json" \
  -d '{
    "paymentId": "PAY-0001",
    "debtorAccountnumber": "NL91ABNA0417164300",
    "amountReceived": 450.00,
    "transactionDescription": "1401541457 P4145478"
  }'
```

---

## Automatic cancellation (bank transfer)

A scheduled sweep cancels any `BANK_TRANSFER` reservation still in `PENDING_PAYMENT` whose full
amount has **not** been received by **2 days before** the start date.

- Cron-scheduled — default daily at `01:00` (`reservation.auto-cancel.cron`, 6-field Spring cron).
- The deadline window is configurable via `reservation.auto-cancel.days-before-start` (default `2`):
  a reservation becomes a candidate once `startDate <= today + days-before-start`.
- Each candidate is re-checked and cancelled in its own transaction, so a payment that arrives
  mid-sweep still wins — a `CONFIRMED` booking is never cancelled.
- Cancelling frees the room: the overlap check ignores `CANCELLED` rows.

---

## Error responses

Errors are returned as RFC 7807 `application/problem+json` with a machine-readable `code` and a `timestamp`.

| Status | `code`                                   | When                                                        |
|--------|------------------------------------------|-------------------------------------------------------------|
| 400    | `VALIDATION_FAILED`                      | Bean-validation failure on the request body.                |
| 400    | `MALFORMED_REQUEST`                      | Unparseable JSON or unknown enum value.                     |
| 400    | `INVALID_RESERVATION`                    | Duration > 30 days, bad date range, or overlapping booking. |
| 400    | `INVALID_PAYMENT_REFERENCE`             | `paymentReference` missing (credit card) or unknown upstream.|
| 405    | `METHOD_NOT_ALLOWED`                     | Wrong HTTP method for the route.                            |
| 415    | `UNSUPPORTED_MEDIA_TYPE`                 | Request `Content-Type` is not JSON.                         |
| 422    | `CREDIT_CARD_PAYMENT_REJECTED`           | Upstream returned `REJECTED` for the reference.             |
| 502    | `CREDIT_CARD_PAYMENT_SERVICE_UNAVAILABLE`| credit-card-payment-service is unreachable / errored.       |

---

## H2 console

Enabled at `http://localhost:8080/h2-console`:

- JDBC URL: `jdbc:h2:mem:roomreservation;DB_CLOSE_DELAY=-1`
- User: `sa`
- Password: *(empty)*

---

## Project layout

```
controller/  REST endpoints (reservations, admin demo)
facade/      use-case orchestration (createReservation, applyBankTransferPayment, cancelUnpaidBankTransfer)
service/     per-table services, status resolution, room registration
events/      Kafka consumer + event payload
scheduler/   auto-cancel job
client/      credit-card-payment-service REST client
mapper/      MapStruct request/response mapping
models/      JPA entities + enums
repository/  Spring Data JPA repositories
exception/   domain exceptions + RFC 7807 handler
config/      Kafka error handler / DLT, REST client, scheduling
```

## Design notes

- The credit-card status check is an HTTP call made **outside** any DB transaction, so a slow
  upstream never holds a database connection; the transactional insert (room lock → overlap check →
  reservation + payment rows) is a separate unit.
- Concurrent bookings of the same room are serialized with a per-room pessimistic lock;
  bank-transfer payment accrual uses optimistic (`@Version`) locking.
- Bank-transfer events are idempotent (deduplicated by `paymentId`).
