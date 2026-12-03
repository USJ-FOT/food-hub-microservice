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

---

## 4. Kafka Topics & Event Catalog

Kafka Broker: `localhost:9092` (Docker container: `foodhub-kafka`).

| Topic Name | Partitions | Publisher | Consumers | Purpose |
|---|---|---|---|---|
| `menu.item.created` | 3 | `menu-service` | `order-service` (`foodhub-order-menu-group`) | Adds new food items to the order projection |
| `menu.item.updated` | 3 | `menu-service` | `order-service` (`foodhub-order-menu-group`) | Updates name, description, price, and category |
| `menu.item.availability-changed` | 3 | `menu-service` | `order-service` (`foodhub-order-menu-group`) | Toggles item availability (true/false) |
| `menu.item.deleted` | 3 | `menu-service` | `order-service` (`foodhub-order-menu-group`) | Marks item unavailable in projection |
| `order.created` | 3 | `order-service` | *(Future services)* | Emits full order details when submitted |
| `order.cancelled` | 3 | `order-service` | *(Future services)* | Emits order cancellation notifications |
| `order.confirmed` | 3 | `order-service` | `kitchen-service` (`foodhub-kitchen-group`) | Emitted when an order becomes CONFIRMED: items, special instructions, scheduled time (no customer personal data). Creates the kitchen ticket |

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
