# Bidtrax

[![Java](https://img.shields.io/badge/Java-21-orange.svg)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.0-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![React](https://img.shields.io/badge/React-19-61DAFB.svg)](https://react.dev/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-blue.svg)](https://www.postgresql.org/)
[![Docker](https://img.shields.io/badge/Docker-Ready-2496ED.svg)](https://www.docker.com/)

Full-stack real-time online auction platform built with **Java 21**, **Spring Boot 4.1**, **PostgreSQL 16**, and **React**. Designed around concurrency safety under simultaneous bidding, transactional WebSocket broadcasting, stateless JWT authentication, and automated auction lifecycle management.

---
## System Architecture

![Bidtrax System Architecture](docs/architecture.jpeg)

* **Nginx:** Serves the React SPA and acts as a reverse proxy / round-robin load balancer for HTTP REST and WebSocket (STOMP) traffic.
* **Scaled Spring Boot Backend (`backend-1`, `backend-2`):** Handles stateless REST API requests alongside stateful STOMP WebSocket sessions.
* **Redis Pub/Sub:** Performs fire-and-forget event fan-out across all backend replicas to sync live bids to connected clients.
* **PostgreSQL:** Primary transactional data store hosting the `shedlock` table for distributed scheduled-task locking.

## Key Architectural Decisions & Engineering Deep Dive


### 1. Why Stateless JWT Authentication? (Scaling Without Sticky Sessions)

**The Problem:**
Traditional session-based authentication stores user session data in the server's RAM (`JSESSIONID`). When scaling to 2 or more backend instances behind a load balancer, a user who logs in on `backend-1` gets `401 Unauthorized` when their next request hits `backend-2` unless you add sticky sessions or externalize session storage.

**The Solution:**
Bidtrax uses **stateless JWT (JSON Web Token)** authentication via Spring Security. Upon login, the server signs a token containing the user's identity and roles using a shared `JWT_SECRET`. Every backend replica independently validates the token signature without querying a session store or sharing memory.

---

### 2. Why Nginx? (Reverse Proxy, Load Balancing & WebSocket Upgrades)

**The Problem:**
When scaling a backend horizontally (`docker compose up --scale backend=2`), you cannot bind both containers to host port `8080`. Exposing internal containers directly forces the frontend to know every backend IP/port, causes CORS headaches, and gives clients no single entry point. Furthermore, standard HTTP reverse proxies break WebSocket connections unless explicitly configured to handle protocol upgrades.

**The Solution:**
Backend containers use `expose: ["8080"]` (accessible only inside the isolated Docker network), while **Nginx** sits in front on port `3000` (mapped to container port `80`) and handles three critical jobs:
1. **Static SPA Hosting (`/`):** Serves the compiled React bundle with `try_files $uri$uri/ /index.html` so client-side routing works seamlessly on page refresh.
2. **Dynamic Load Balancing (`/api/`):** Uses Docker's embedded DNS resolver (`resolver 127.0.0.11 valid=5s ipv6=off;`) with a variable upstream (`set $backend "http://backend:8080"; proxy_pass $backend;`).
   - *Why a variable + `resolver`?* Without it, Nginx resolves `backend` only **once at startup**. If you scale from 1 to 2 replicas or restart a crashed backend container (giving it a new IP), Nginx would continue routing traffic to the dead IP and return `502 Bad Gateway`.
   - *Why `ipv6=off`?* In Docker Desktop on Windows, DNS lookups can return IPv6 addresses that Tomcat isn't bound to, causing intermittent `502` errors.
3. **WebSocket Protocol Upgrade (`/ws`):** Configures HTTP/1.1 with `Upgrade $http_upgrade` and `Connection "upgrade"` headers so persistent, bidirectional STOMP/WebSocket TCP connections survive the proxy hop.

---

### 3. Why Redis Pub/Sub? (Solving the WebSocket Split-Brain Problem)

**The Problem:**
HTTP REST requests are **stateless** — any backend instance can handle `GET /api/v1/auctions/42` because PostgreSQL holds the state. However, **WebSocket (STOMP) connections are stateful**. When a user opens an auction page, their browser holds an open TCP socket to **one specific** backend container.

Spring's built-in `SimpleBroker` stores active topic subscriptions (`/topic/auctions/42`) in an in-memory map inside that **single JVM**:
- **User A** connects via WebSocket to `backend-1`.
- **User B** connects via WebSocket to `backend-2`.
- **User B** places a bid → `backend-2` saves it to PostgreSQL and broadcasts to its *local* memory.
- **Result:** User B sees the new price immediately, while User A sees stale data until they manually refresh the page. This is the classic **split-brain WebSocket problem**.

**The Solution:**
Instead of sending WebSocket frames directly to `SimpMessagingTemplate` after a bid, Bidtrax decouples event publishing from local delivery using **Redis Pub/Sub**:
1. On startup (`RedisPubSubConfig`), **every** backend replica opens a persistent connection and executes `SUBSCRIBE bidtrax:auction-events`.
2. When a bid succeeds and commits (`AuctionEventListener`), the handling replica publishes a JSON envelope (`AuctionBroadcastMessage`) containing the target STOMP destination and payload to Redis via `PUBLISH bidtrax:auction-events`.
3. **Redis acts as a lightweight, in-memory broadcast bus:** it immediately pushes the message down the open TCP connections of **all** subscribed backend replicas (`backend-1`, `backend-2`, ...).
4. Each replica receives the message and invokes its local `SimpMessagingTemplate.convertAndSend(destination, payload)`, updating all WebSocket clients connected to that replica simultaneously.

**Design Trade-offs (Why Pub/Sub instead of Kafka/RabbitMQ?):**
- Redis Pub/Sub is **fire-and-forget (ephemeral)** — it does not persist messages to disk. If a backend replica drops for 2 seconds and misses a broadcast, it won't replay it.
- For a real-time auction UI, this trade-off is ideal: **PostgreSQL is the Source of Truth**. When a disconnected client reconnects or refreshes, it fetches the authoritative state from the database via REST. Redis Pub/Sub delivers ultra-low-latency fan-out without the operational overhead of managing Kafka topics or RabbitMQ exchanges.
- **Failure Isolation:** Publishing to Redis is wrapped in a `try/catch` block inside the `AFTER_COMMIT` listener. If Redis is temporarily unreachable, the already-committed bid in PostgreSQL remains valid and the user's HTTP request does not fail with `500 Internal Server Error`.

---

### 4. Concurrency Control: Optimistic Locking (`@Version`) + Retry in a Separate Bean

**The Problem:**
If two users submit competing bids at the exact same millisecond, a naive read-modify-write flow (`SELECT currentPrice` → `if newBid > currentPrice` → `UPDATE`) suffers from a **lost update race condition**, allowing a lower bid to overwrite a higher one.

**The Solution:**
- The `Auction` entity uses JPA **Optimistic Locking** (`@Version`). Every update includes `WHERE id = ? AND version = ?`.
- If two transactions read version `5` concurrently, the first to commit increments the version to `6`. The second fails with `OptimisticLockingFailureException`.
- A **retry loop runs in a separate Spring bean** outside the `@Transactional` boundary.
  - *Why a separate bean?* Calling a `@Transactional` method from within the same class (`this.placeBid()`) bypasses Spring's AOP proxy, meaning retries would reuse the same stale Hibernate first-level cache and fail repeatedly. Executing the retry outside the transaction forces each attempt to open a fresh transaction and read the latest committed state from PostgreSQL.

**Why Optimistic Locking instead of Pessimistic Locking (`SELECT ... FOR UPDATE`)?**
- Pessimistic locks hold database row locks for the entire duration of the transaction, serializing reads/writes and risking connection pool exhaustion under high traffic.
- Optimistic locking allows reads and validation to proceed in parallel without blocking database connections, retrying only on the rare millisecond collision.

---

### 5. Event Integrity: `@TransactionalEventListener(AFTER_COMMIT)`

**The Problem:**
Broadcasting a WebSocket update *inside* the bid transaction creates a phantom-state bug: if the database commit fails or rolls back after the broadcast, clients see a bid price that does not actually exist in the database.

**The Solution:**
`AuctionEventListener` uses `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)`. Spring holds the domain event in memory until PostgreSQL confirms the `COMMIT` succeeded. Only then is the event published to Redis and fanned out to connected browsers.

---

### 6. Why ShedLock? (Preventing Duplicate Scheduled Tasks)

**The Problem:**
`AuctionExpirationScheduler` runs every 5 seconds (`@Scheduled(fixedDelay = 5000)`) to close expired auctions. When running multiple replicas, **every replica triggers the scheduler independently**. Even with optimistic locking protecting data integrity, multiple replicas waste database connections, generate noisy `OptimisticLockingFailureException` logs, and risk publishing duplicate `AUCTION_ENDED` events.

**The Solution:**
Bidtrax integrates **ShedLock** backed by **PostgreSQL** (`JdbcTemplateLockProvider`) using a dedicated `shedlock` table managed by Flyway (`PRIMARY KEY (name)`):
- Before executing `closeExpiredAuctions()`, Spring AOP attempts an atomic `INSERT`/`UPDATE` on the `shedlock` row.
- PostgreSQL's row-level locking guarantees **only one replica acquires the lock** for that execution window; all others skip immediately.
- **Key Configuration Choices:**
  - `usingDbTime()`: Uses PostgreSQL's `CURRENT_TIMESTAMP` instead of individual container clocks, preventing bugs caused by **clock drift** between replicas.
  - `lockAtMostFor = "PT30S"`: Crash-safety valve — if the lock-holding container crashes mid-execution, the lock automatically expires after 30 seconds so another replica can take over.
  - `lockAtLeastFor = "PT4S"`: Holds the lock for at least 4 seconds (for a 5-second schedule) so that if the task finishes in 15ms, a slightly lagging replica won't re-run it within the same cycle.

---

### 7. Testing Strategy: Unit, Testcontainers & Playwright E2E

**The Problem:**
In-memory databases like **H2** behave differently from PostgreSQL in SQL dialects, locking semantics, and Flyway migrations. Tests passing against H2 can still fail in production.

**The Solution:**
- **Unit & WebMvc Slice Tests (`./mvnw test`):** Fast feedback on business logic, validation, and security rules without loading the full context.
- **Integration Tests with Testcontainers (`./mvnw verify`):** Spins up a real PostgreSQL container to verify Flyway migrations, JPA queries, and concurrent bidding/optimistic locking behavior against the actual database engine.
- **Playwright E2E T

## Project Structure

```text
Bidtrax/
├── Bidtrax/                          # Spring Boot Backend
│   └── src/main/java/com/webapp/bidtrax
│       ├── auction/                  # Auction entity, lifecycle rules, expiration scheduler
│       ├── auth/                     # Registration, login, credential validation, JWT issuance
│       ├── bid/                      # Bid placement, optimistic lock retry loop, bid history
│       ├── common/
│       │   ├── config/               # Clock, OpenAPI/Swagger, Scheduling, WebSocket/STOMP config
│       │   └── exception/            # Global @RestControllerAdvice and standardized ErrorResponse
│       ├── security/                 # SecurityFilterChain, JwtService, JwtAuthenticationFilter
│       └── user/                     # User entity and repository
├── frontend/                         # React + Vite SPA & Nginx Reverse Proxy
│   ├── e2e/                          # Multi-context Playwright real-time E2E tests
│   └── src/
│       ├── api/                      # Fetch client with automatic JWT header injection
│       ├── context/                  # AuthContext state management
│       ├── hooks/                    # useAuctionSocket (STOMP) and useCountdown hooks
│       └── pages/                    # AuctionsList, AuctionDetail, CreateAuction, Auth
└── docker-compose.yml                # Orchestrates PostgreSQL, Backend, and Frontend/Nginx
```

---

## Quick Start

### 1. Run Full Stack with Docker Compose
Start PostgreSQL 16, the Spring Boot backend, and the React/Nginx frontend with a single command from the repository root:

```bash
docker compose up --build -d
```

Once started:
- **Web App (React + Nginx):** `http://localhost:3000`
- **Swagger UI:** `http://localhost:8080/swagger-ui/index.html`
- **OpenAPI Spec:** `http://localhost:8080/v3/api-docs`
- **Health Check:** `http://localhost:8080/actuator/health`

### 2. Local Development (IDE + Vite + Dockerized Postgres)
If running the backend from IntelliJ IDEA and the frontend via Vite dev server:

```bash
# Terminal 1: Start PostgreSQL
docker compose up -d postgres

# Terminal 2: Run Spring Boot backend
cd Bidtrax
./mvnw spring-boot:run

# Terminal 3: Run React frontend
cd frontend
npm install
npm run dev
```

---

## API & WebSocket Reference

| Method / Protocol | Endpoint | Auth | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/register` | Public | Register user and issue JWT |
| `POST` | `/api/v1/auth/login` | Public | Authenticate user and issue JWT |
| `GET` | `/api/v1/auctions` | Public | Paginated list of active auctions |
| `GET` | `/api/v1/auctions/{id}` | Public | Get auction state, current price, and winner |
| `POST` | `/api/v1/auctions` | Bearer JWT | Create a new auction as the authenticated seller |
| `GET` | `/api/v1/auctions/{auctionId}/bids` | Public | Retrieve chronological bid history |
| `POST` | `/api/v1/auctions/{auctionId}/bids` | Bearer JWT | Submit a higher bid on an active auction |
| `WS (STOMP)` | `/ws` → `/topic/auctions/{id}` | Public | Real-time `BID_PLACED` and `AUCTION_ENDED` events |

### Standardized Error Responses
All validation, security, and concurrency errors follow a consistent structure:
```json
{
  "timestamp": "2026-12-08T17:15:30Z",
  "status": 409,
  "error": "Conflict",
  "message": "Could not place bid due to high concurrency, try again"
}
```

---

## Testing & CI

The project uses a two-tier automated test suite executed on every push via **GitHub Actions**:

1. **Backend Unit, Slice & Testcontainers Integration Tests (`Bidtrax/`):**
   ```bash
   cd Bidtrax
   ./mvnw verify
   ```
   - **Unit & Web MVC Slice Tests:** Domain validation, fixed `Clock` scheduler expiration, optimistic lock retry behavior, and Spring Security access rules.
   - **Integration & Concurrency Tests (`@Testcontainers`):** Real PostgreSQL 16 container verifying Flyway migrations, JWT auth (`AuthAndSecurityIT`), multi-threaded simultaneous bidding (`BidConcurrencyIT`), and STOMP WebSocket broadcasts (`AuctionWebSocketIT`).

2. **Full-Stack End-to-End Tests (`frontend/`):**
   ```bash
   cd frontend
   npm run test:e2e
   ```
   - **Playwright Multi-Context E2E (`live-bidding.spec.js`):** Spins up two isolated browser contexts (seller and bidder) and verifies real-time WebSocket price and bid history updates without page reloads.
3. ** Concurrency & Load Testing (k6)

To validate optimistic locking (`@Version`) and multi-instance consistency under high contention, `load-tests/bidding-spike.js` simulates **150 concurrent bidders** (`450` total bid attempts) competing on a single auction behind Nginx with **2 Spring Boot backend replicas** (`--scale backend=2`) and Redis Pub/Sub enabled.

| Metric | Result | What It Proves |
| :--- | :---: | :--- |
| **Total Bid Attempts** | `450` | 150 concurrent VUs × 3 rapid bids on 1 auction |
| **Accepted Bids (`201`)** | `32` | Strictly monotonically increasing prices persisted |
| **Business Rejected (`422`)** | `413` | Stale bids rejected cleanly once `currentPrice` advanced |
| **Optimistic Conflicts (`409`)** | `5` | Simultaneous row updates caught by JPA `@Version` |
| **Unexpected / Server Errors (`5xx`)** | `0` | Zero deadlocks, race conditions, or lost updates |
| **Latency (`p95`)** | `584 ms` | End-to-end across Nginx, 2x Spring Boot, PostgreSQL & Redis |
