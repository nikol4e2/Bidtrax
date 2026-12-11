# Bidtrax

[![Java](https://img.shields.io/badge/Java-21-orange.svg)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.0-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![React](https://img.shields.io/badge/React-19-61DAFB.svg)](https://react.dev/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-blue.svg)](https://www.postgresql.org/)
[![Docker](https://img.shields.io/badge/Docker-Ready-2496ED.svg)](https://www.docker.com/)

Full-stack real-time online auction platform built with **Java 21**, **Spring Boot 4.1**, **PostgreSQL 16**, and **React**. Designed around concurrency safety under simultaneous bidding, transactional WebSocket broadcasting, stateless JWT authentication, and automated auction lifecycle management.

---

## Engineering Highlights

- **Concurrency Control (Optimistic Locking + Retry):** Simultaneous bids on the same auction are protected with JPA `@Version` optimistic locking. Conflicting transactions automatically retry against fresh database state instead of overwriting higher bids or failing silently.
- **Transactional Real-Time Updates (STOMP + `AFTER_COMMIT`):** Live bid updates and auction closures are pushed over WebSockets (`/ws` via STOMP `/topic/auctions/{id}`). Events are dispatched strictly inside `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` so clients never receive notifications for rolled-back transactions.
- **Stateless JWT Security:** Custom `OncePerRequestFilter` validates signed HMAC-SHA tokens and binds requests directly to `@AuthenticationPrincipal UserPrincipal`, preventing client-side `sellerId` or `bidderId` spoofing.
- **Isolated Scheduled Expiration:** A `@Scheduled` background worker scans expired `ACTIVE` auctions and closes them individually inside isolated transactions (`AuctionClosingService`), ensuring a single lock contention never blocks the rest of the batch.
- **Deterministic Time (`java.time.Clock`):** All expiration checks, JWT timestamps, and scheduler queries rely on an injected `Clock` bean rather than static `Instant.now()`, enabling deterministic, sleep-free unit and integration tests.
- **Schema-First Migrations:** PostgreSQL schema is versioned with **Flyway** while Hibernate runs in `ddl-auto=validate` mode.

---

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
