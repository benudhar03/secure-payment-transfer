# secure-payment-transfer

A Java 21 / Spring Boot sample project for learning banking transfers and payment orchestration in a modular-monolith architecture.

## Included use cases

### Banking
- Create and retrieve bank accounts.
- Balance enquiry through account retrieval.
- Internal account-to-account transfer.
- Positive amount, account status, currency and sufficient-funds validation.
- Idempotent transfer API using `Idempotency-Key`.
- Pessimistic row locking (`SELECT ... FOR UPDATE` through JPA).
- Deterministic account lock ordering to reduce deadlock risk.
- Double-entry ledger: one DEBIT and one CREDIT record per successful transfer.

### Card payment orchestration
- Payment initiation with idempotency.
- Simulated authorization and one capture operation per payment (the capture may be for less than the authorized amount).
- Full and partial refunds, with cumulative refund validation.
- Authorization reversal / void.
- Payment status lookup.
- Adapter implementations for Visa, Mastercard, American Express, Discover and RuPay.
- A deterministic simulator rule: amounts with a fractional part of `.99` are declined; other amounts are approved. This is only to make demos repeatable.

### Operations
- Webhook event receipt with provider + event ID deduplication.
- Reconciliation summary run showing total, pending and failed payments.
- REST API validation and centralized error responses.
- Flyway schema migration and Swagger UI.

## Important domain notes

- Visa, Mastercard, American Express, Discover and RuPay are represented as **simulated network adapters**. They are not live integrations. In a real card payment architecture, a merchant commonly connects through an acquirer / processor, which routes transactions to the card network and issuer.
- UPI and ACH are different payment rails, not card networks. They can be added as separate rail adapters.
- This sample never accepts or stores raw card PAN or CVV. A production integration should use a PCI-compliant provider/tokenization flow.
- A timeout must not be interpreted as a definitive decline. A production system should persist an UNKNOWN/PENDING outcome, query the provider, consume signed webhooks, and reconcile against provider/bank reports.
- The reconciliation endpoint in this starter is an operational summary, not a full three-way financial reconciliation. Full reconciliation requires importing provider settlement files and bank statements, matching by stable references, and recording exceptions.
- The project is a teaching starter, not production-ready banking software. Add authentication/authorization, audit trails, outbox + Kafka, retry/DLQ, observability, rate limiting, secret management, stronger webhook signature verification, and provider certification before production use.

## Requirements

- JDK 21
- Maven 3.9+
- Docker Desktop (or a local PostgreSQL 17 instance)

## Run locally

1. Start PostgreSQL:

   ```bash
   docker compose up -d
   ```

2. Start the Spring Boot application:

   ```bash
   mvn spring-boot:run
   ```

3. Open Swagger UI:

   `http://localhost:8080/swagger-ui.html`

4. Health check (basic):

   `http://localhost:8080/actuator` is not included; use Swagger or call an API endpoint.

## API examples

### Create accounts

```bash
curl -X POST http://localhost:8080/api/accounts \
  -H "Content-Type: application/json" \
  -d '{
    "customerId": 1001,
    "accountNumber": "100000000001",
    "currency": "INR",
    "openingBalance": 50000.00
  }'
```

Create a second account with a different account number and customer ID as needed.

### Transfer money

```bash
curl -X POST http://localhost:8080/api/transfers \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: transfer-demo-001" \
  -d '{
    "fromAccountId": 1,
    "toAccountId": 2,
    "amount": 2500.00,
    "currency": "INR",
    "description": "Rent split"
  }'
```

Repeat the exact same request with the same idempotency key: the original transfer response is returned without debiting twice. Reuse the key with a different payload: the API returns HTTP 409.

### Initiate and authorize a card payment

```bash
curl -X POST http://localhost:8080/api/payments \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: payment-demo-001" \
  -d '{
    "merchantReference": "ORDER-10001",
    "amount": 1250.00,
    "currency": "INR",
    "network": "VISA"
  }'
```

Use the returned `paymentId`:

```bash
curl -X POST http://localhost:8080/api/payments/{paymentId}/authorize
curl -X POST "http://localhost:8080/api/payments/{paymentId}/capture?amount=1250.00"
curl http://localhost:8080/api/payments/{paymentId}
```

Try `amount: 100.99` to simulate a decline during authorization.

### Refund or reverse

```bash
curl -X POST http://localhost:8080/api/payments/{paymentId}/refunds \
  -H "Content-Type: application/json" \
  -d '{"amount": 300.00}'
```

Reversal is for an authorized-but-not-captured payment:

```bash
curl -X POST http://localhost:8080/api/payments/{paymentId}/reverse
```

### Webhook deduplication

```bash
curl -X POST http://localhost:8080/api/webhooks/VISA \
  -H "X-Event-Id: evt-10001" \
  -H "X-Event-Type: PAYMENT_CAPTURED"
```

Repeat the same provider/event ID to see duplicate detection.

### Reconciliation summary

```bash
curl -X POST http://localhost:8080/api/reconciliation/run
curl http://localhost:8080/api/reconciliation/latest
```

## Suggested interview walkthrough

1. Create two accounts and execute a transfer.
2. Explain why both account rows are locked and why lock order is deterministic.
3. Explain why debit, credit, transfer record and ledger entries commit atomically.
4. Retry with the same idempotency key and explain at-most-once business effect.
5. Create a Visa/Mastercard/Amex payment, authorize and capture it.
6. Simulate a decline, perform a partial refund, and reverse an authorization.
7. Send a duplicate webhook and explain event deduplication.
8. Run reconciliation and explain why production reconciliation needs external settlement reports.

## Next engineering increments

- Add customer profile and beneficiary management.
- Add a transactional outbox and Kafka publisher/consumer.
- Add provider timeout simulation and status inquiry / recovery worker.
- Add settlement-file ingestion and a reconciliation exception table.
- Add transfer reversal as a compensating ledger transaction (never delete or mutate historical ledger entries).
- Add Testcontainers integration tests and concurrency tests.
- Add OAuth2 resource server, roles, audit logging, metrics and tracing.
