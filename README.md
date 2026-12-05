# FoodHub Microservices Platform

FoodHub is an event-driven and REST microservices platform for smart food ordering and restaurant management built with **Java 21**, **Spring Boot 4.1.2**, **Spring Data JPA**, **PostgreSQL**, and **Apache Kafka**.

---

## 1. Architecture Overview

FoodHub uses an asynchronous, event-driven microservices architecture powered by **Apache Kafka**:

```text
                           FRONTEND / CLIENTS
                                   │
                                   │ HTTP REST
                                   ▼
                       ┌───────────────────────┐
                       │      API GATEWAY      │
                       │     (Port: 8080)      │
                       └───────────┬───────────┘
                                   │
                ┌──────────────────┴──────────────────┐
                │                                     │
                ▼                                     ▼
        ┌───────────────┐                     ┌───────────────┐
        │  MENU SERVICE │                     │ ORDER SERVICE │
        │ (Port: 8082)  │                     │ (Port: 8083)  │
        └───┬───────┬───┘                     └───┬───────┬───┘
            │       │                             │       │
            │       ▼                             │       ▼
            │   (Publishes)                   (Publishes)
            │   ┌───────────────────────────┐     │   ┌───────────────────────────┐
            │   │ menu.item.created         │     │   │ order.created             │
            │   │ menu.item.updated         │     │   │ order.cancelled           │
            │   │ menu.item.availability... │     │   └─────────────┬─────────────┘
            │   │ menu.item.deleted         │     │                 │
            │   └─────────────┬─────────────┘     │                 ▼
            │                 │                   │        [APACHE KAFKA: 9092]
            │                 ▼                   │         Future Consumers:
            │        [APACHE KAFKA: 9092]         │        (Kitchen, Payment,
            │                 │                   │         Delivery, Notif.)
            │                 ▼ (Consumes)        │
            │      ┌─────────────────────────┐    │
            │      │  order_menu_items       │    │
            │      │  (Local Projection)     │    │
            │      └──────────┬──────────────┘    │
            ▼                 ▼                   ▼
    ┌───────────────┐         └───────────►┌───────────────┐
    │  PostgreSQL   │                      │  PostgreSQL   │
    │foodhub_menu_db│                      │foodhub_order_db
    └───────────────┘                      └───────────────┘
```

---

## 2. Key Architectural Decisions

### 2.1 Complete Asynchronous Decoupling via Local Menu Projection
- **Problem Avoided**: Synchronous REST calls between services for order creation introduce runtime coupling and single points of failure.
- **Solution**: `order-service` consumes Kafka menu events and populates an internal `order_menu_items` projection table in `order_db`.
- **Validation**: Item existence, availability, and prices are verified against this local projection. Even if `menu-service` is stopped, order placement proceeds uninterrupted.
- **Eventual Consistency**: Menu updates reach `order-service` asynchronously within milliseconds over Kafka.

### 2.2 Historical Price Immutability
- When an order is placed, a snapshot of the item name and unit price is copied into `OrderItem`.
- Subsequent menu price adjustments do not alter past orders.

---

## 3. Microservice Catalog & Ports

| Service | Port | Application Name | Stack | Primary Responsibilities |
|---|---|---|---|---|
| **API Gateway** | `8080` | `api-gateway` | Spring Cloud Gateway (WebFlux) | Single client entry point, direct service routing, CORS |
| **Menu Service** | `8082` | `menu-service` | Spring Boot 4.1.2, JPA, Kafka | Food catalog, pricing, availability toggling, event publishing |
| **Order Service** | `8083` | `order-service` | Spring Boot 4.1.2, JPA, Kafka | Order placement via local menu projection, status workflow, order events |
| **Kitchen Service** | `8086` | `kitchen-service` | Spring Boot 4.1.2, JPA, PostgreSQL | Kitchen tickets for confirmed orders, preparation status, fulfilment hand-off |
| **Fulfilment Service** | `8085` | `fulfilment-service` | Spring Boot 4.1.2, JPA, PostgreSQL, Kafka | Customer collection, delivery staff assignment, delivery status |

---

## 4. Kafka Topics & Event Catalog

Kafka Broker: `localhost:9092` (Docker container: `foodhub-kafka`).

| Topic Name | Partitions | Publisher | Consumers | Purpose |
|---|---|---|---|---|
| `menu.item.created` | 3 | `menu-service` | `order-service` (`foodhub-order-menu-group`) | Adds new food items to the order projection |
| `menu.item.updated` | 3 | `menu-service` | `order-service` (`foodhub-order-menu-group`) | Updates name, description, price, and category |
| `menu.item.availability-changed` | 3 | `menu-service` | `order-service` (`foodhub-order-menu-group`) | Toggles item availability (true/false) |
| `menu.item.deleted` | 3 | `menu-service` | `order-service` (`foodhub-order-menu-group`) | Marks item unavailable in projection |
| `order.created` | 3 | `order-service` | `fulfilment-service` (`foodhub-fulfilment-group`) | Emits full order details when submitted; fulfilment keeps only the fulfilment type and delivery address |
| `order.cancelled` | 3 | `order-service` | `payment-service`, `kitchen-service` (`foodhub-kitchen-group`) | Emits order cancellation notifications to cancel pending payments and queued kitchen tickets |
| `order.confirmed` | 3 | `order-service` | `kitchen-service` (`foodhub-kitchen-group`) | Emitted when an order becomes CONFIRMED: items, special instructions, scheduled time (no customer personal data). Creates the kitchen ticket |
| `kitchen.ticket.status-changed` | 3 | `kitchen-service` | `order-service` (`foodhub-order-kitchen-group`), `fulfilment-service` (`foodhub-fulfilment-group`) | Propagates kitchen ticket transitions (`PREPARING`, `READY`) to `order-service` and provides reliable fallback creation of fulfilment records on `READY` |
| `fulfilment.status-changed` | 3 | `fulfilment-service` | `order-service` (`foodhub-order-fulfilment-group`) | Propagates `OUT_FOR_DELIVERY`, `DELIVERED`, and `COLLECTED` transitions to `order-service` |

---

## 5. REST API Reference

### 5.1 Menu Service (`:8082` or via Gateway `:8080/api/menu-items`)
- `POST   /api/menu-items` - Create menu item (triggers `menu.item.created`)
- `GET    /api/menu-items` - List all menu items
- `GET    /api/menu-items/{id}` - Get item by ID
- `PUT    /api/menu-items/{id}` - Update item details (triggers `menu.item.updated`)
- `DELETE /api/menu-items/{id}` - Delete item (triggers `menu.item.deleted`)
- `PATCH  /api/menu-items/{id}/availability` - Toggle availability (triggers `menu.item.availability-changed`)
- `GET    /api/menu-items/available` - Get all available items
- `GET    /api/menu-items/category/{categoryId}` - Filter by category

### 5.2 Order Service (`:8083` or via Gateway `:8080/api/orders`)
- `POST   /api/orders` - Place order (validated via local projection; triggers `order.created`)
- `GET    /api/orders` - List all orders
- `GET    /api/orders/paged` - List orders with pagination
- `GET    /api/orders/{id}` - Get order by ID
- `GET    /api/orders/customer?email=...` - Get orders for customer
- `PATCH  /api/orders/{id}/status` - Advance order workflow status
- `PATCH  /api/orders/{id}/cancel` - Cancel order if PENDING or CONFIRMED (triggers `order.cancelled`)

---

## 6. How to Run the System

### Prerequisites
1. Java 21 JDK installed.
2. PostgreSQL running on `localhost:5432` with databases `foodhub_menu_db` and `foodhub_order_db`.
3. Kafka 4.4.0 running on `localhost:9092` (via Docker Desktop container `foodhub-kafka`).

### Running the Services
1. **Ensure Kafka is running**:
   ```powershell
   docker start foodhub-kafka
   ```
2. **Start Menu Service** (`:8082`):
   ```powershell
   cd D:\foodhub-project\menu-service
   .\mvnw.cmd spring-boot:run
   ```
3. **Start Order Service** (`:8083`):
   ```powershell
   cd D:\foodhub-project\order-service
   .\mvnw.cmd spring-boot:run
   ```
4. **Start API Gateway** (`:8080`):
   ```powershell
   cd D:\foodhub-project\api-gateway
   .\mvnw.cmd spring-boot:run
   ```

---

## 7. Kitchen Service (`:8086`)

Kitchen staff see each confirmed order's items, quantities, customizations and special
instructions, prepare it, and move its ticket through **RECEIVED → PREPARING → READY**.
Restaurant staff can read the latest status by ticket ID or order ID. Scheduled orders are
listed earliest first.

Tickets are created **automatically**: when an order is set to CONFIRMED
(`PATCH /api/orders/{id}/status`), order-service publishes `order.confirmed` and kitchen-service
creates a RECEIVED ticket. Redelivered events are ignored (one ticket per order); invalid or
malformed events are logged and skipped. `POST /api/kitchen/tickets` remains for manual creation.

Through the API Gateway, all endpoints are also available at `http://localhost:8080/api/kitchen/**`.

### 7.1 Endpoints
- `POST  /api/kitchen/tickets` - Create a ticket for a confirmed order (one per `orderId`; duplicate → `409`)
- `GET   /api/kitchen/tickets?status=&page=&size=` - List tickets, oldest first (`size` ≤ 100)
- `GET   /api/kitchen/tickets/{id}` - Get a ticket with its items
- `GET   /api/kitchen/tickets/order/{orderId}` - Get the ticket / latest status for an order
- `GET   /api/kitchen/tickets/scheduled?status=&page=&size=` - Scheduled tickets, sorted by `scheduledTime`
- `PATCH /api/kitchen/tickets/{id}/status` - Advance status; only `RECEIVED→PREPARING→READY` (anything else → `409`)

Errors use one JSON shape: `timestamp`, `status`, `error`, `message`, `path`, `requestId`, and `errors` (per-field, for validation).

When a ticket becomes **READY**, the service calls the Delivery & Fulfilment Service
(`POST {FULFILMENT_SERVICE_URL}/api/fulfilment/orders`) after the change is committed. If that
service is unreachable or rejects the call, the failure is logged and the ticket stays READY.

### 7.2 Environment variables (names only; see `kitchen-service/.env.example`)
| Variable | Purpose |
|---|---|
| `SERVER_PORT` | HTTP port (default `8086`) |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL `kitchen_db` connection (no default password: startup fails if missing) |
| `FULFILMENT_SERVICE_URL` | Base URL of the Fulfilment Service (default `http://localhost:8085`) |
| `FULFILMENT_CONNECT_TIMEOUT`, `FULFILMENT_READ_TIMEOUT` | HTTP timeouts for the fulfilment call |
| `API_DOCS_ENABLED` | Enables Swagger UI at `/swagger-ui.html` (default `false`) |
| `KAFKA_BOOTSTRAP_SERVERS` | Kafka broker (default `localhost:9092`; `kafka:29092` inside docker compose) |
| `KAFKA_CONSUMER_GROUP` | Consumer group for `order.confirmed` (default `foodhub-kitchen-group`) |
| `KAFKA_CONSUMER_ENABLED` | Set `false` to run without Kafka (manual ticket creation only) |
| `KITCHEN_DB_USER`, `KITCHEN_DB_PASSWORD` | docker compose only: credentials for the `kitchen-db` container |

### 7.3 Run
**With Docker** (PostgreSQL + service): create a `.env` next to `docker-compose.yml` with
`KITCHEN_DB_USER` and `KITCHEN_DB_PASSWORD`, then:
```powershell
docker compose up -d --build kafka kitchen-db kitchen-service
```

**Locally**: start only the database with `docker compose up -d kitchen-db`, set the variables from
`.env.example` (`DB_URL=jdbc:postgresql://localhost:5433/kitchen_db`), then:
```powershell
cd kitchen-service
.\mvnw.cmd spring-boot:run
```

### 7.4 Tests
```powershell
cd kitchen-service
.\mvnw.cmd test
```
Tests use an in-memory H2 database, so they need neither PostgreSQL nor the Fulfilment Service.

---

## 8. Delivery & Fulfilment Service (`:8085`)

Takes over once an order is **READY**. The fulfilment type decides what happens:

- **COLLECTION**: `AWAITING_COLLECTION → COLLECTED` when the customer picks it up.
- **DELIVERY**: `UNASSIGNED → ASSIGNED → OUT_FOR_DELIVERY → DELIVERED`. Restaurant staff assign an
  available delivery staff member (who becomes unavailable); the courier moves it out for delivery and
  marks it delivered (which makes them available again). The final status stays recorded for customer lookup.

Invalid transitions return `409`. Each step moves one status forward; final statuses cannot change.

**How records are created:** when a kitchen ticket becomes READY, kitchen-service calls
`POST /api/fulfilment/orders` with `{orderId, kitchenTicketId, readyAt}`. The fulfilment type and delivery
address come from order-service's `order.created` event, which this service consumes and keeps as a small
local copy (order ID, type, address only; no customer name, email or phone). It never reads another
service's database. `type` and `deliveryAddress` can also be given in the request for manual creation.

### 8.1 Endpoints
`{orderId}` is order-service's order ID; `{id}` is the fulfilment record ID returned on create.
- `POST  /api/fulfilment/orders` - Create a record (DELIVERY without address → `400`; duplicate `orderId` → `409`; type unknown → `422`)
- `GET   /api/fulfilment/orders/{orderId}` - Customer/restaurant status lookup
- `GET   /api/fulfilment/orders?status=&type=&page=&size=` - List, oldest first (`size` ≤ 100)
- `PATCH /api/fulfilment/orders/{id}/assign` - Body `{"staffId": "..."}`; only UNASSIGNED deliveries, only available staff (else `409`)
- `PATCH /api/fulfilment/orders/{id}/status` - Body `{"status": "..."}`; COLLECTED, OUT_FOR_DELIVERY or DELIVERED
- `POST  /api/fulfilment/delivery-staff` - Body `{"name": "...", "phone": "+9477..."}`; starts available (duplicate phone → `409`)
- `GET   /api/fulfilment/delivery-staff?available=true` - Staff free for a delivery
- `GET   /api/fulfilment/delivery-staff/{id}/orders` - A staff member's current and past deliveries

Errors use the same JSON shape as the Kitchen Service. Through the API Gateway, all endpoints are also
available at `http://localhost:8080/api/fulfilment/**`.

### 8.2 Environment variables (names only; see `fulfilment-service/.env.example`)
| Variable | Purpose |
|---|---|
| `SERVER_PORT` | HTTP port (default `8085`) |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL `fulfilment_db` (defaults `localhost:5434` / `fulfilment_user`; no default password) |
| `KAFKA_BOOTSTRAP_SERVERS`, `KAFKA_CONSUMER_GROUP`, `KAFKA_CONSUMER_ENABLED` | `order.created` consumer (set `KAFKA_CONSUMER_ENABLED=false` to run without Kafka) |
| `API_DOCS_ENABLED` | Enables Swagger UI (default `false`) |
| `FULFILMENT_DB_USER`, `FULFILMENT_DB_PASSWORD` | docker compose only: credentials for the `fulfilment-db` container |

### 8.3 Run
**With Docker** (Kafka + both databases + kitchen + fulfilment): put `KITCHEN_DB_USER`, `KITCHEN_DB_PASSWORD`,
`FULFILMENT_DB_USER` and `FULFILMENT_DB_PASSWORD` in a `.env` next to `docker-compose.yml`, then:
```powershell
docker compose up -d --build kafka kitchen-db kitchen-service fulfilment-db fulfilment-service
```
Inside compose, kitchen-service reaches this service at `http://fulfilment-service:8085`.

**Locally**: `docker compose up -d fulfilment-db`, set the variables from `.env.example`, then:
```powershell
cd fulfilment-service
.\mvnw.cmd spring-boot:run
```

### 8.4 Tests
```powershell
cd fulfilment-service
.\mvnw.cmd test
```
Tests use an in-memory H2 database and never connect to Kafka.
