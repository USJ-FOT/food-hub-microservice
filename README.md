# FoodHub Microservices Platform

FoodHub is an event-driven and REST microservices platform for smart food ordering, kitchen operations, payments, and delivery fulfilment built with **Java 21**, **Spring Boot 4.x**, **Spring Cloud Gateway**, **Spring Data JPA**, **PostgreSQL**, **Supabase Auth**, **Stripe**, and **Apache Kafka 4.4.0**.

---

## 1. Architecture Overview

FoodHub combines an **API Gateway** (for centralized JWT verification, PostgreSQL-backed RBAC, and routing) with **6 domain microservices** communicating asynchronously via **Apache Kafka** and selectively via resilient synchronous HTTP where immediate validation or handoff is required:

```text
                                 FRONTEND / CLIENTS
                                         │
                                         │ HTTP REST (Bearer JWT)
                                         ▼
                         ┌───────────────────────────────┐
                         │          API GATEWAY          │
                         │          (Port: 8080)         │
                         │  JWKS Auth + RBAC + Routing   │
                         └─┬───┬─────┬─────┬─────┬─────┬─┘
                           │   │     │     │     │     │
         ┌─────────────────┘   │     │     │     │     └─────────────────┐
         ▼                     ▼     │     │     ▼                       ▼
┌─────────────────┐   ┌────────────┐ │     │ ┌──────────────┐   ┌──────────────────┐
│  USER SERVICE   │   │MENU SERVICE│ │     │ │KITCHEN SVC   │   │FULFILMENT SERVICE│
│  (Port: 8081)   │   │(Port: 8082)│ │     │ │(Port: 8086)  ├──►│   (Port: 8085)   │
│ Supabase + PG   │   │foodhub_menu│ │     │ │  kitchen_db  │   │  fulfilment_db   │
└─────────────────┘   └─────┬──────┘ │     │ └──────▲───────┘   └────────▲─────────┘
         ▲                  │        │     │        │                    │
         │ (Internal        │        ▼     ▼        │                    │
         │  role/JWKS)      │ ┌──────────────┐ ┌────┴──────────┐         │
         └──────────────────┼─┤ORDER SERVICE │ │PAYMENT SERVICE│         │
           (from Gateway)   │ │(Port: 8083)  │◄┤ (Port: 8084)  │         │
                            │ │foodhub_order │ │foodhub_payment│         │
                            │ └──────┬───────┘ └──────▲────────┘         │
                            │        │                │ (Stripe)         │
                            ▼        ▼                ▼                  │
                       ┌─────────────────────────────────────────────────┘
                       │         [ APACHE KAFKA :9092 / :29092 ]
                       │
                       │  menu.item.{created,updated,availability-changed,deleted}
                       │  order.{created,confirmed,cancelled}
                       │  payment.{initiated,succeeded,failed,refunded,cancelled}
                       │  kitchen.ticket.status-changed
                       │  fulfilment.status-changed
                       └─────────────────────────────────────────────────
```

---

## 2. Key Architectural Decisions

### 2.1 Asynchronous Decoupling via Local Projections
- **Order Menu Projection**: `order-service` consumes `menu.item.*` events into an internal `order_menu_items` table (with `eventVersion` and `lastEventId` idempotency guards). Item existence, availability, and pricing are validated locally without synchronous calls to `menu-service`.
- **Fulfilment Delivery Info Projection**: `fulfilment-service` consumes `order.created` and caches only `(orderId, type, deliveryAddress)` in `order_delivery_info`—never storing customer PII or querying `order-service`'s database.

### 2.2 Historical Price Immutability
- When an order is placed, `order-service` snapshots `menuItemName` and `unitPrice` into `OrderItem`. Subsequent menu price adjustments do not alter historical orders.

### 2.3 Transactional Outbox & Reliable State Propagation
- **Transactional Outbox (`payment-service`)**: Payment state transitions and Kafka domain events (`payment.*`) are persisted atomically in `outbox_events` and published reliably by a scheduled poller (every `5s`), alongside `processed_webhook_events` deduplication and `Idempotency-Key` support.
- **After-Commit State Sync (`kitchen-service` & `fulfilment-service` → `order-service`)**:
  - `kitchen-service` publishes `kitchen.ticket.status-changed` after transaction commit so `order-service` advances to `PREPARING` and `READY`.
  - When a ticket becomes `READY`, `kitchen-service` invokes `POST /api/fulfilment/orders` (with `Idempotency-Key: <kitchenTicketId>`), while `fulfilment-service` also consumes `kitchen.ticket.status-changed` (`READY`) as a reliable Kafka fallback.
  - `fulfilment-service` publishes `fulfilment.status-changed` after commit so `order-service` advances to `OUT_FOR_DELIVERY`, `DELIVERED`, or `COLLECTED`.

### 2.4 Centralized JWKS JWT Verification & Authoritative PostgreSQL RBAC
- `api-gateway` verifies asymmetric Supabase JWTs (`RS256`/`ES256` via JWKS; `alg=none` and symmetric algorithms like `HS256` are rejected).
- Roles are **not** trusted from JWT claims; instead, the gateway resolves authoritative roles and account status (`ACTIVE`) from `user-service` via `GET /api/users/internal/roles` (protected by `X-Gateway-Internal-Key` and cached for 60s) and injects downstream user context headers.

---

## 3. Microservice Catalog & Ports

| Service | Port | Application Name | Stack | Database | Primary Responsibilities |
|---|---|---|---|---|---|
| **API Gateway** | `8080` | `api-gateway` | Spring Boot `4.1.2`, Spring Cloud `2025.1.4` (WebFlux) | None | Single client entry point, JWKS JWT verification, RBAC enforcement, CORS, routing |
| **User Service** | `8081` | `user-service` | Spring Boot `4.2.1-SNAPSHOT`, JPA, Security, Supabase, Resend | Supabase PostgreSQL | Authentication, user profiles, role management, internal RBAC/JWKS lookup |
| **Menu Service** | `8082` | `menu-service` | Spring Boot `4.1.2`, JPA, Kafka | `foodhub_menu_db` | Categories, menu catalog, pricing, availability toggling, menu Kafka events |
| **Order Service** | `8083` | `order-service` | Spring Boot `4.1.2`, JPA, Kafka | `foodhub_order_db` | Order placement via local menu projection, status & payment sync, order events |
| **Payment Service** | `8084` | `payment-service` | Spring Boot `4.2.0`, JPA, Flyway, Kafka, Stripe SDK | `foodhub_payment_db` | Stripe PaymentIntents, refunds, webhook handling, transactional outbox |
| **Fulfilment Service** | `8085` | `fulfilment-service` | Spring Boot `4.1.2`, JPA, Kafka | `fulfilment_db` | Collection handoff, delivery courier assignment, delivery status tracking |
| **Kitchen Service** | `8086` | `kitchen-service` | Spring Boot `4.1.2`, JPA, Kafka | `kitchen_db` | Kitchen tickets for confirmed orders, prep workflow, fulfilment handoff |

---

## 4. Authentication & Role-Based Access Control (RBAC)

FoodHub defines five RBAC roles (`RoleName`): `CUSTOMER`, `KITCHEN_STAFF`, `DELIVERY_STAFF`, `RESTAURANT_MANAGER`, `ADMIN`.

### Gateway Security Model
- **JWKS Resolution Order**: `SUPABASE_JWKS_URI` → derived `{SUPABASE_PROJECT_URL}/auth/v1/.well-known/jwks.json` → auto-discovery from `user-service` (`GET /api/users/internal/jwt-config`).
- **Blocked Externally**: `/api/users/internal/**` returns `403` (`denyAll`) through the gateway.
- **Public (`permitAll`)**:
  - `OPTIONS /**`
  - `GET /actuator/health`, `GET /actuator/info`, `GET /api/health`
  - `POST /api/auth/register`, `POST /api/auth/login`, `POST /api/auth/refresh`
  - `GET /api/menu/**`, `GET /api/menu-items/**`, `GET /api/categories/**` *(except `/unavailable`)*
  - `POST /api/v1/payments/webhook/stripe`
- **Protected Routes (Summary)**:
  - **Auth & Users**: `/api/auth/me` (any authenticated role); `GET /api/roles/**` & `GET /api/users` (`ADMIN`, `RESTAURANT_MANAGER`); `GET/PUT /api/users/**` (any authenticated role, self/admin enforced in `user-service`); `POST/DELETE /api/users/**`, role assignment/revocation, status updates (`ADMIN`).
  - **Menu**: `GET .../unavailable` & `PATCH .../availability` (`RESTAURANT_MANAGER`, `KITCHEN_STAFF`, `ADMIN`); `POST/PUT/DELETE` on menu/categories (`RESTAURANT_MANAGER`, `ADMIN`).
  - **Orders**: `POST /api/orders` & `PATCH /api/orders/*/cancel` (`CUSTOMER`, `RESTAURANT_MANAGER`, `ADMIN`); `PATCH /api/orders/*/status` & `.../payment-status` (`RESTAURANT_MANAGER`, `ADMIN`); listing/search/filter (`RESTAURANT_MANAGER`, `KITCHEN_STAFF`, `ADMIN`); single-order/customer lookup (`CUSTOMER`, `RESTAURANT_MANAGER`, `KITCHEN_STAFF`, `DELIVERY_STAFF`, `ADMIN`).
  - **Payments**: `POST /api/v1/payments/*/refund` (`RESTAURANT_MANAGER`, `ADMIN`); create/cancel/read payments (`CUSTOMER`, `RESTAURANT_MANAGER`, `ADMIN`).
  - **Kitchen**: `GET /api/kitchen/tickets/order/**` (all 5 roles); all other `GET/POST/PATCH /api/kitchen/**` (`KITCHEN_STAFF`, `RESTAURANT_MANAGER`, `ADMIN`).
  - **Fulfilment**: `GET /api/fulfilment/orders` (`RESTAURANT_MANAGER`, `KITCHEN_STAFF`, `DELIVERY_STAFF`, `ADMIN`); `GET /api/fulfilment/orders/*` (all 5 roles); `POST /api/fulfilment/orders` (`KITCHEN_STAFF`, `RESTAURANT_MANAGER`, `ADMIN`); assign courier & register courier (`RESTAURANT_MANAGER`, `ADMIN`); update delivery/collection status (`DELIVERY_STAFF`, `RESTAURANT_MANAGER`, `ADMIN`); view delivery staff (`DELIVERY_STAFF`, `RESTAURANT_MANAGER`, `ADMIN`).

---

## 5. Kafka Topics & Event Catalog

Kafka Broker: `localhost:9092` on host / `kafka:29092` inside Docker Compose (`foodhub-kafka`, Apache Kafka `4.4.0`). All topics use **3 partitions**.

| Topic Name | Publisher | Consumers (Group ID) | Purpose |
|---|---|---|---|
| `menu.item.created` | `menu-service` | `order-service` (`foodhub-order-menu-group`) | Adds new menu item to `order_menu_items` projection |
| `menu.item.updated` | `menu-service` | `order-service` (`foodhub-order-menu-group`) | Updates name, description, price, imageUrl, and category |
| `menu.item.availability-changed` | `menu-service` | `order-service` (`foodhub-order-menu-group`) | Updates `available` flag in `order_menu_items` |
| `menu.item.deleted` | `menu-service` | `order-service` (`foodhub-order-menu-group`) | Marks item unavailable in `order_menu_items` |
| `order.created` | `order-service` | `fulfilment-service` (`foodhub-fulfilment-group`) | Caches `(orderId, fulfillmentType, deliveryAddress)` in `order_delivery_info` |
| `order.confirmed` | `order-service` | `kitchen-service` (`foodhub-kitchen-group`) | Emits confirmed order items/instructions/schedule (no PII) to create a `RECEIVED` kitchen ticket |
| `order.cancelled` | `order-service` | `payment-service` (`foodhub-payment-group`), `kitchen-service` (`foodhub-kitchen-group`) | Cancels pending payments (and Stripe PaymentIntents) and `RECEIVED` kitchen tickets |
| `payment.initiated` | `payment-service` | *(domain event)* | Emitted via outbox when a payment intent is created |
| `payment.succeeded` | `payment-service` | `order-service` (`foodhub-order-payment-group`) | Updates `order.paymentStatus` to `PAID` |
| `payment.failed` | `payment-service` | `order-service` (`foodhub-order-payment-group`) | Updates `order.paymentStatus` to `FAILED` |
| `payment.refunded` | `payment-service` | `order-service` (`foodhub-order-payment-group`) | Updates `order.paymentStatus` to `REFUNDED` on full refund |
| `payment.cancelled` | `payment-service` | *(domain event)* | Emitted via outbox when a pending payment is cancelled |
| `kitchen.ticket.status-changed` | `kitchen-service` | `order-service` (`foodhub-order-kitchen-group`), `fulfilment-service` (`foodhub-fulfilment-group`) | Syncs `PREPARING` / `READY` to `order-service`; fallback trigger for fulfilment record creation on `READY` |
| `fulfilment.status-changed` | `fulfilment-service` | `order-service` (`foodhub-order-fulfilment-group`) | Syncs `OUT_FOR_DELIVERY`, `DELIVERED`, and `COLLECTED` to `order-service` |

---

## 6. Service Reference & REST APIs

### 6.1 API Gateway (`:8080`)

Routes requests to all six backend services (`discovery.locator.enabled: false`):

| Service | Gateway Path Predicates | Default Target URL |
|---|---|---|
| `user-service` | `/api/auth/**`, `/api/users/**`, `/api/roles/**`, `/api/health` | `http://localhost:8081` |
| `menu-service` | `/api/menu/**`, `/api/menu-items/**`, `/api/categories/**` | `http://localhost:8082` |
| `order-service` | `/api/orders/**` | `http://localhost:8083` |
| `payment-service` | `/api/v1/payments/**` | `http://localhost:8084` |
| `fulfilment-service` | `/api/fulfilment/**` | `http://localhost:8085` |
| `kitchen-service` | `/api/kitchen/**` | `http://localhost:8086` |

- **Environment variables** (see `api-gateway/.env.example`): `JWT_SECURITY_ENABLED`, `SUPABASE_PROJECT_URL`, `SUPABASE_JWKS_URI`, `SUPABASE_JWT_ISSUER`, `SUPABASE_JWT_AUDIENCE`, `JWT_ROLE_CACHE_TTL_SECONDS`, `INTERNAL_API_KEY`, `USER_SERVICE_URL`, `MENU_SERVICE_URL`, `ORDER_SERVICE_URL`, `PAYMENT_SERVICE_URL`, `FULFILMENT_SERVICE_URL`, `KITCHEN_SERVICE_URL`.
- **Run & Test**:
  ```powershell
  cd D:\foodhub-project\api-gateway
  .\mvnw.cmd spring-boot:run
  .\mvnw.cmd test
  ```

---

### 6.2 User & Auth Service (`:8081`)

Manages Supabase authentication flows, user accounts, RBAC roles (`users`, `roles`, `user_roles`, `addresses`), and transactional welcome emails via Resend.

#### Endpoints (Direct `:8081` or Gateway `:8080`)
- `GET    /api/health` - Service health status (`UP`, timestamp)
- `POST   /api/auth/register` - Register via Supabase Auth + create local user with `CUSTOMER` role + send welcome email (`201`)
- `POST   /api/auth/login` - Authenticate via Supabase password grant and return JWT + PostgreSQL roles
- `POST   /api/auth/refresh` - Refresh Supabase access token
- `GET    /api/auth/me` - Get/provision current authenticated user profile
- `GET    /api/roles` - List all FoodHub RBAC roles
- `POST   /api/users` - Create user (`ADMIN`)
- `GET    /api/users` - List all users with roles (`ADMIN`, `RESTAURANT_MANAGER`)
- `GET    /api/users/{id}` - Get user profile by UUID (`ADMIN` or owner)
- `GET    /api/users/email/{email}` - Get user profile by email (`ADMIN` or owner)
- `PUT    /api/users/{id}` - Update `firstName`, `lastName`, `phone` (`ADMIN` or owner)
- `PATCH  /api/users/{id}/status` - Update user status: `ACTIVE`, `INACTIVE`, `SUSPENDED` (`ADMIN`)
- `DELETE /api/users/{id}` - Delete user (`ADMIN`, `204`)
- `GET    /api/users/{id}/roles` - Get user's roles (`ADMIN` or owner)
- `POST   /api/users/{id}/roles` - Assign role to user (`ADMIN`)
- `DELETE /api/users/{id}/roles/{roleName}` - Revoke role (`ADMIN`; prevents removing last role)
- `GET    /api/users/internal/roles` - Gateway-only internal role lookup (`X-Gateway-Internal-Key`)
- `GET    /api/users/internal/jwt-config` - Gateway-only JWKS/issuer discovery (`X-Gateway-Internal-Key`)

- **Environment variables** (`user-service/.env.example`): `SERVER_PORT`, `SUPABASE_DB_URL`, `SUPABASE_DB_USER`, `SUPABASE_DB_PASSWORD`, `SUPABASE_PROJECT_URL`, `SUPABASE_ANON_KEY`, `SUPABASE_JWKS_URI`, `SUPABASE_JWT_ISSUER`, `SUPABASE_JWT_AUDIENCE`, `INTERNAL_API_KEY`, `RESENDER_API_KEY`, `RESENDER_FROM_EMAIL`.
- **Run & Test** (copy `user-service/.env.example` to `user-service/.env.local`):
  ```powershell
  cd D:\foodhub-project\user-service
  .\run.ps1
  .\mvnw.cmd test
  ```

---

### 6.3 Menu Service (`:8082`)

Manages food categories (`categories`) and menu items (`menu_items`) in `foodhub_menu_db` and emits Kafka catalog events.

#### Endpoints (Direct `:8082` or Gateway `:8080`)
- **Categories (`/api/categories`)**:
  - `POST   /api/categories` - Create category (`201`; duplicate name → `409`)
  - `GET    /api/categories` - List all categories
  - `GET    /api/categories/{id}` - Get category by ID
  - `PUT    /api/categories/{id}` - Update category
  - `DELETE /api/categories/{id}` - Delete category (`409` if referenced by menu items)
- **Menu Items (`/api/menu` and `/api/menu-items` are both mapped)**:
  - `POST   /api/menu-items` - Create menu item (`201`; triggers `menu.item.created`)
  - `GET    /api/menu-items` - List all menu items
  - `GET    /api/menu-items/{id}` - Get item by ID
  - `PUT    /api/menu-items/{id}` - Update item details (triggers `menu.item.updated`)
  - `DELETE /api/menu-items/{id}` - Delete item (`204`; triggers `menu.item.deleted`)
  - `PATCH  /api/menu-items/{id}/availability` - Toggle availability (triggers `menu.item.availability-changed`)
  - `GET    /api/menu-items/category/{categoryId}` - Filter by category
  - `GET    /api/menu-items/search?name=...` - Search menu items by name
  - `GET    /api/menu-items/available` - List available items
  - `GET    /api/menu-items/unavailable` - List unavailable items (staff/manager/admin)
  - `GET    /api/menu-items/filter?minPrice=&maxPrice=` - Filter by price range

- **Environment variables**: `DB_URL` (default `jdbc:postgresql://localhost:5432/foodhub_menu_db`), `DB_USERNAME` (`postgres`), `DB_PASSWORD` (`postgres`), `KAFKA_BOOTSTRAP_SERVERS` (`localhost:9092`).
- **Run & Test**:
  ```powershell
  cd D:\foodhub-project\menu-service
  .\mvnw.cmd spring-boot:run
  .\mvnw.cmd test
  ```

---

### 6.4 Order Service (`:8083`)

Manages customer orders (`orders`, `order_items`) and the local menu projection (`order_menu_items`) in `foodhub_order_db`. Supports `COLLECTION` and `DELIVERY` (`deliveryFee`: `250.00` by default for delivery, `0` for collection) and scheduled orders (`scheduledOrder` + future `scheduledFor`).

#### Order & Payment Workflows
- **Order Status**: `PENDING → CONFIRMED → PREPARING → READY → OUT_FOR_DELIVERY → DELIVERED` (for `DELIVERY`) or `READY → COLLECTED` (for `COLLECTION`). Orders can also be `REJECTED` (from `PENDING`) or `CANCELLED` (from `PENDING` or `CONFIRMED`).
- **Payment Status**: `PENDING`, `PAID`, `FAILED`, `REFUNDED` (updated manually or automatically via `payment.*` Kafka events).

#### Endpoints (Direct `:8083` or Gateway `:8080/api/orders`)
- `POST   /api/orders` - Place order (validated against `order_menu_items`; triggers `order.created`)
- `GET    /api/orders` - List all orders
- `GET    /api/orders/paged` - Paginated orders (`page`, `size`, `sort`)
- `GET    /api/orders/{id}` - Get order by ID
- `GET    /api/orders/number/{orderNumber}` - Get order by order number (`ORD-...`)
- `GET    /api/orders/customer?email=...` - List orders for customer email
- `GET    /api/orders/status/{status}` - Filter by `OrderStatus`
- `GET    /api/orders/fulfillment/{type}` - Filter by `COLLECTION` or `DELIVERY`
- `GET    /api/orders/scheduled` - List scheduled orders sorted by `scheduledFor`
- `GET    /api/orders/search?keyword=...` - Search by order number, customer name, email, or phone
- `GET    /api/orders/search/paged?keyword=...` - Paginated search
- `PATCH  /api/orders/{id}/status` - Advance order status (`CONFIRMED` emits `order.confirmed`; `CANCELLED` emits `order.cancelled`)
- `PATCH  /api/orders/{id}/payment-status` - Update payment status
- `PATCH  /api/orders/{id}/cancel` - Cancel if `PENDING` or `CONFIRMED` (emits `order.cancelled`)

- **Environment variables**: `DB_URL` (`jdbc:postgresql://localhost:5432/foodhub_order_db`), `DB_USERNAME` (`postgres`), `DB_PASSWORD` (`postgres`), `KAFKA_BOOTSTRAP_SERVERS` (`localhost:9092`), `DELIVERY_FEE` (`250.00`).
- **Run & Test**:
  ```powershell
  cd D:\foodhub-project\order-service
  .\mvnw.cmd spring-boot:run
  .\mvnw.cmd test
  ```

---

### 6.5 Payment Service (`:8084`)

Handles Stripe PaymentIntents, full/partial refunds, Stripe webhook processing, and transactional outbox event publishing (`payments`, `refunds`, `processed_webhook_events`, `outbox_events` in `foodhub_payment_db` managed with Flyway).

#### Endpoints (Direct `:8084` or Gateway `:8080/api/v1/payments`)
- `POST   /api/v1/payments` - Create payment & Stripe PaymentIntent (`Idempotency-Key` supported; verifies order state and `totalAmount` against `order-service`; returns `clientSecret`)
- `GET    /api/v1/payments/{paymentId}` - Get payment details
- `GET    /api/v1/payments/order/{orderId}` - List payments for an order
- `GET    /api/v1/payments/customer/{customerId}` - Paginated customer payment history
- `POST   /api/v1/payments/{paymentId}/cancel` - Cancel an `INITIATED` or `PENDING` payment and its Stripe PaymentIntent
- `POST   /api/v1/payments/{paymentId}/refund` - Create full or partial Stripe refund (`SUCCEEDED` / `PARTIALLY_REFUNDED`)
- `GET    /api/v1/payments/{paymentId}/refunds` - List refunds for a payment
- `POST   /api/v1/payments/webhook/stripe` - Stripe webhook receiver (verifies `Stripe-Signature`, deduplicates by event ID, updates payment status, writes outbox events)

- **Environment variables** (`payment-service/.env.example`): `SERVER_PORT`, `DATABASE_URL` (`jdbc:postgresql://localhost:5432/foodhub_payment_db`), `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET`, `STRIPE_DEFAULT_CURRENCY` (`LKR`), `KAFKA_BOOTSTRAP_SERVERS`, `KAFKA_CONSUMER_GROUP` (`foodhub-payment-group`), `ORDER_SERVICE_URL` (`http://localhost:8083`), `PAYMENT_SECURITY_ENABLED` (`false`), `PAYMENT_API_KEY`.
- **Run & Test**:
  ```powershell
  cd D:\foodhub-project\payment-service
  .\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local
  .\mvnw.cmd test
  ```
  Or build/run with Docker via `payment-service/Dockerfile`:
  ```powershell
  docker build -t foodhub-payment-service ./payment-service
  docker run -p 8084:8084 --env-file ./payment-service/.env foodhub-payment-service
  ```

---

### 6.6 Delivery & Fulfilment Service (`:8085`)

Takes over once an order is **READY** (via `kitchen-service` HTTP handoff or `kitchen.ticket.status-changed` `READY` fallback):
- **COLLECTION**: `AWAITING_COLLECTION → COLLECTED`
- **DELIVERY**: `UNASSIGNED → ASSIGNED → OUT_FOR_DELIVERY → DELIVERED` (assigning makes the courier unavailable; `DELIVERED` frees the courier).

Invalid transitions return `409`. Errors share the JSON shape: `timestamp`, `status`, `error`, `message`, `path`, `requestId`, `errors`.

#### Endpoints (Direct `:8085` or Gateway `:8080/api/fulfilment`)
- `POST   /api/fulfilment/orders` - Create fulfilment record (`DELIVERY` without address → `400`; duplicate `orderId` → `409`; unknown type → `422`)
- `GET    /api/fulfilment/orders/{orderId}` - Customer/staff status lookup by `orderId`
- `GET    /api/fulfilment/orders?status=&type=&page=&size=` - List records, oldest first (`size` ≤ 100)
- `PATCH  /api/fulfilment/orders/{id}/assign` - Assign delivery staff (`{"staffId": "..."}`) to `UNASSIGNED` delivery
- `PATCH  /api/fulfilment/orders/{id}/status` - Transition to `COLLECTED`, `OUT_FOR_DELIVERY`, or `DELIVERED` (emits `fulfilment.status-changed`)
- `POST   /api/fulfilment/delivery-staff` - Register delivery courier (`{"name": "...", "phone": "+9477..."}`; duplicate phone → `409`)
- `GET    /api/fulfilment/delivery-staff?available=true` - List delivery staff (filterable by availability)
- `GET    /api/fulfilment/delivery-staff/{id}/orders` - List deliveries assigned to a staff member

- **Environment variables** (`fulfilment-service/.env.example`): `SERVER_PORT` (`8085`), `DB_URL` (`jdbc:postgresql://localhost:5434/fulfilment_db`), `DB_USERNAME`, `DB_PASSWORD`, `KAFKA_BOOTSTRAP_SERVERS`, `KAFKA_CONSUMER_GROUP` (`foodhub-fulfilment-group`), `KAFKA_CONSUMER_ENABLED`, `API_DOCS_ENABLED`, compose-only `FULFILMENT_DB_USER` & `FULFILMENT_DB_PASSWORD`.
- **Run & Test**:
  ```powershell
  # Via Docker Compose (from repo root, with .env configured)
  docker compose up -d --build kafka fulfilment-db fulfilment-service

  # Locally (DB in Docker, app on host)
  docker compose up -d fulfilment-db
  cd D:\foodhub-project\fulfilment-service
  .\mvnw.cmd spring-boot:run
  .\mvnw.cmd test
  ```

---

### 6.7 Kitchen Service (`:8086`)

Creates kitchen tickets automatically from `order.confirmed` (one ticket per `orderId`; duplicate events ignored) and cancels `RECEIVED` tickets on `order.cancelled`. Staff advance tickets through **RECEIVED → PREPARING → READY**, emitting `kitchen.ticket.status-changed` and handing off `READY` tickets to `fulfilment-service` (`POST {FULFILMENT_SERVICE_URL}/api/fulfilment/orders`).

#### Endpoints (Direct `:8086` or Gateway `:8080/api/kitchen`)
- `POST   /api/kitchen/tickets` - Manually create a ticket for a confirmed order (duplicate `orderId` → `409`)
- `GET    /api/kitchen/tickets?status=&page=&size=` - List tickets, oldest first (`size` ≤ 100)
- `GET    /api/kitchen/tickets/scheduled?status=&page=&size=` - List scheduled tickets sorted by `scheduledTime`
- `GET    /api/kitchen/tickets/{id}` - Get ticket with items
- `GET    /api/kitchen/tickets/order/{orderId}` - Get ticket / latest status by `orderId`
- `PATCH  /api/kitchen/tickets/{id}/status` - Advance status (`RECEIVED → PREPARING → READY`; invalid → `409`)

- **Environment variables** (`kitchen-service/.env.example`): `SERVER_PORT` (`8086`), `DB_URL` (`jdbc:postgresql://localhost:5433/kitchen_db`), `DB_USERNAME`, `DB_PASSWORD`, `FULFILMENT_SERVICE_URL` (`http://localhost:8085`), `FULFILMENT_CONNECT_TIMEOUT`, `FULFILMENT_READ_TIMEOUT`, `API_DOCS_ENABLED`, `KAFKA_BOOTSTRAP_SERVERS`, `KAFKA_CONSUMER_GROUP` (`foodhub-kitchen-group`), `KAFKA_CONSUMER_ENABLED`, compose-only `KITCHEN_DB_USER` & `KITCHEN_DB_PASSWORD`.
- **Run & Test**:
  ```powershell
  # Via Docker Compose (from repo root, with .env configured)
  docker compose up -d --build kafka kitchen-db kitchen-service

  # Locally (DB in Docker, app on host)
  docker compose up -d kitchen-db
  cd D:\foodhub-project\kitchen-service
  .\mvnw.cmd spring-boot:run
  .\mvnw.cmd test
  ```

---

## 7. Running the Full System

### Prerequisites
1. **Java 21 JDK** installed.
2. **Docker Desktop** (for Apache Kafka `4.4.0`, `kitchen-db`, `fulfilment-db`, and optional containerized `kitchen-service` / `fulfilment-service`).
3. **PostgreSQL** on `localhost:5432` with databases `foodhub_menu_db`, `foodhub_order_db`, and `foodhub_payment_db`.
4. **External Credentials** (for full auth, email, and payments):
   - **Supabase** project URL, anon key, and PostgreSQL connection (`user-service` & `api-gateway`).
   - **Resend** API key (`user-service`).
   - **Stripe** secret key & webhook secret (`payment-service`).

### Quick Start
1. **Start infrastructure & containerized services**:
   Copy root `.env.example` to `.env`, set `KITCHEN_DB_USER`, `KITCHEN_DB_PASSWORD`, `FULFILMENT_DB_USER`, `FULFILMENT_DB_PASSWORD`, then:
   ```powershell
   docker compose up -d --build kafka kitchen-db kitchen-service fulfilment-db fulfilment-service
   ```
2. **Start remaining services locally** (in separate terminals, with each service's env vars configured):
   - `user-service` (`:8081`): `cd user-service; .\run.ps1`
   - `menu-service` (`:8082`): `cd menu-service; .\mvnw.cmd spring-boot:run`
   - `order-service` (`:8083`): `cd order-service; .\mvnw.cmd spring-boot:run`
   - `payment-service` (`:8084`): `cd payment-service; .\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=local`
   - `api-gateway` (`:8080`): `cd api-gateway; .\mvnw.cmd spring-boot:run`
3. **Run tests** for any service (all test suites use an in-memory H2 database and do not require PostgreSQL or Kafka):
   ```powershell
   .\mvnw.cmd test
   ```
