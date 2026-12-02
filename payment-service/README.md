# FoodHub Payment Service

Independent microservice for handling payment initiation, Stripe PaymentIntents, refunds (full and partial), payment cancellations, Stripe webhook processing, and reliable Kafka event publishing for the FoodHub platform.

## Service Responsibilities

- Create and track payment records in PostgreSQL using `BigDecimal` monetary precision.
- Verify authoritative order totals and statuses with `order-service` before initiating payments.
- Initiate Stripe `PaymentIntent`s and return client secrets for frontend confirmation.
- Process full and partial refunds via Stripe while tracking `refundedAmount` separately from the original transaction amount.
- Cancel `INITIATED` or `PENDING` payments on demand or when `order.cancelled` is consumed from Kafka.
- Verify Stripe webhook signatures (`Stripe-Signature`) and process webhook events idempotently.
- Publish payment lifecycle events reliably to Apache Kafka using the **Transactional Outbox** pattern.

## Architecture

Layered Spring Boot architecture under `com.foodhub.payment`:

- `client/` — `OrderServiceClient` (`RestClient`) for synchronous order verification.
- `config/` — `StripeConfig`, `KafkaConfig`, `SecurityConfig`, `OpenApiConfig`.
- `controller/` — `PaymentController`, `StripeWebhookController`.
- `dto/` — Request/response DTOs and uniform `ApiResponse<T>` envelope.
- `entity/` — JPA entities (`Payment`, `Refund`, `ProcessedWebhookEvent`, `OutboxEvent`).
- `enums/` — `PaymentStatus`, `RefundStatus`, `OutboxStatus`.
- `event/` — Kafka event payloads (`PaymentEvent`, `OrderCancelledEvent`).
- `exception/` — Domain exceptions and `GlobalExceptionHandler`.
- `kafka/` — `PaymentEventProducer`, `PaymentEventConsumer`.
- `repository/` — Spring Data JPA repositories.
- `service/` — `PaymentService`, `StripePaymentService`, `StripeWebhookService`, `PaymentEventService`.
- `util/` — `CurrencyUtils` for ISO 4217 validation and smallest-unit conversion.

## Database & Migrations

- **Database**: PostgreSQL (`foodhub_payment_db`)
- **Migrations**: Flyway (`src/main/resources/db/migration/V1__create_payment_tables.sql`), with `spring.jpa.hibernate.ddl-auto=validate` in production.
- **Tables**:
  - `payments` — Core payment records with optimistic locking (`version`), unique `stripe_payment_intent_id` and `idempotency_key`.
  - `refunds` — Individual refund records linked to `payments(id)`.
  - `processed_webhook_events` — Tracks processed `stripe_event_id`s for webhook idempotency.
  - `outbox_events` — Transactional outbox table for guaranteed at-least-once Kafka delivery.

## REST API Endpoints

Base path: `/api/v1/payments`

| Method | Endpoint | Description |
| :--- | :--- | :--- |
| `POST` | `/api/v1/payments` | Create payment & Stripe `PaymentIntent` (supports `Idempotency-Key` header) |
| `GET` | `/api/v1/payments/{paymentId}` | Retrieve payment details |
| `GET` | `/api/v1/payments/order/{orderId}` | Retrieve all payments for an order |
| `GET` | `/api/v1/payments/customer/{customerId}` | Retrieve paginated customer payment history |
| `POST` | `/api/v1/payments/{paymentId}/cancel` | Cancel an `INITIATED` or `PENDING` payment |
| `POST` | `/api/v1/payments/{paymentId}/refund` | Process a full or partial refund |
| `GET` | `/api/v1/payments/{paymentId}/refunds` | List refunds for a payment |
| `POST` | `/api/v1/payments/webhook/stripe` | Receive and verify Stripe webhook events |

## Kafka Topics & Events

### Published Topics (via Transactional Outbox)

- `payment.initiated` (`PaymentInitiatedEvent`)
- `payment.succeeded` (`PaymentSucceededEvent`)
- `payment.failed` (`PaymentFailedEvent`)
- `payment.refunded` (`PaymentRefundedEvent`)
- `payment.cancelled` (`PaymentCancelledEvent`)

### Consumed Topics

- `order.cancelled` — Automatically cancels any active `INITIATED` or `PENDING` payment for the cancelled order.

## Stripe Setup

1. Create a Stripe account and obtain your test Secret Key (`sk_test_...`).
2. Configure a webhook endpoint pointing to `POST /api/v1/payments/webhook/stripe` (or use Stripe CLI: `stripe listen --forward-to localhost:8084/api/v1/payments/webhook/stripe`).
3. Subscribe to events: `payment_intent.succeeded`, `payment_intent.payment_failed`, `payment_intent.canceled`, `charge.refunded`.
4. Set `STRIPE_SECRET_KEY` and `STRIPE_WEBHOOK_SECRET` in your environment.

## Environment Variables

See `.env.example` for all configurable variables:

- `SERVER_PORT` (default: `8084`)
- `DATABASE_URL` (default: `jdbc:postgresql://localhost:5432/foodhub_payment_db`)
- `DATABASE_USERNAME` / `DATABASE_PASSWORD`
- `STRIPE_SECRET_KEY`
- `STRIPE_WEBHOOK_SECRET`
- `STRIPE_DEFAULT_CURRENCY` (default: `LKR`)
- `KAFKA_BOOTSTRAP_SERVERS` (default: `localhost:9092`)
- `ORDER_SERVICE_URL` (default: `http://localhost:8083`)
- `PAYMENT_SECURITY_ENABLED` (default: `false`) / `PAYMENT_API_KEY`

## Running the Service

```bash
cd payment-service
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

Or with Docker:

```bash
docker build -t foodhub-payment-service .
docker run -p 8084:8084 --env-file .env foodhub-payment-service
```

## Executing Tests

```bash
cd payment-service
./mvnw test
```
