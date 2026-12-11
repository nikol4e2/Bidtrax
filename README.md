# Bidtrax

[![Java](https://img.shields.io/badge/Java-21-orange.svg)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1.0-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-blue.svg)](https://www.postgresql.org/)
[![Docker](https://img.shields.io/badge/Docker-Ready-2496ED.svg)](https://www.docker.com/)

Backend REST API for real-time online auctions built with **Java 21**, **Spring Boot 4.1**, and **PostgreSQL**. Designed around concurrency safety under simultaneous bidding, stateless JWT authentication, deterministic time handling, and automated auction lifecycle management.

---

## Engineering Highlights

* **Concurrency Control (Optimistic Locking + Retry):** Simultaneous bids on the same auction are protected with JPA `@Version` optimistic locking. Conflicting transactions automatically retry against fresh database state instead of overwriting higher bids or failing silently.
* **Stateless JWT Security:** Custom `OncePerRequestFilter` validates signed HMAC-SHA tokens and binds requests directly to `@AuthenticationPrincipal UserPrincipal`, preventing client-side `sellerId` or `bidderId` spoofing.
* **Isolated Scheduled Expiration:** A `@Scheduled` background worker scans expired `ACTIVE` auctions and closes them individually inside isolated transactions (`AuctionClosingService`), ensuring a single lock contention never blocks the rest of the batch.
* **Deterministic Time (`java.time.Clock`):** All expiration checks, JWT timestamps, and scheduler queries rely on an injected `Clock` bean rather than static `Instant.now()`, enabling deterministic, sleep-free unit and integration tests.
* **Schema-First Migrations:** PostgreSQL schema is versioned with **Flyway** while Hibernate runs in `ddl-auto=validate` mode.

---

## Project Structure

```text
src/main/java/com/webapp/bidtrax
├── auction/          # Auction entity, lifecycle rules, pagination, expiration scheduler
├── auth/             # Registration, login, credential validation, JWT issuance
├── bid/              # Bid placement, optimistic lock retry loop, bid history
├── common/
│   ├── config/       # Clock, OpenAPI/Swagger, and Scheduling configuration
│   └── exception/    # Global @RestControllerAdvice and standardized ErrorResponse
├── security/         # SecurityFilterChain, JwtService, JwtAuthenticationFilter, UserPrincipal
└── user/             # User entity and repository
```

---

## Quick Start

### 1. Run Full Stack with Docker Compose
Start both PostgreSQL 16 and the Spring Boot application with a single command:

```bash
docker compose up --build
```

Once started:
* **Swagger UI:** `http://localhost:8080/swagger-ui/index.html`
* **OpenAPI Spec:** `http://localhost:8080/v3/api-docs`
* **Health Check:** `http://localhost:8080/actuator/health`

### 2. Local Development (IDE + Dockerized Postgres)
If running `BidtraxApplication` directly from IntelliJ IDEA:

```bash
docker compose up -d postgres
./mvnw spring-boot:run
```

---

## API Walkthrough

### 1. Register & Obtain a JWT Token
```bash
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{
    "email": "nikola@bidtrax.com",
    "displayName": "Nikola",
    "password": "StrongPassword123!"
  }'
```

**Response (`201 Created`):**
```json
{
  "accessToken": "eyJhbGciOiJIUzM4NCJ9...",
  "tokenType": "Bearer",
  "userId": 1,
  "email": "nikola@bidtrax.com",
  "displayName": "Nikola"
}
```

### 2. Create an Auction (Authenticated)
```bash
curl -X POST http://localhost:8080/api/v1/auctions \
  -H "Authorization: Bearer <YOUR_ACCESS_TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Custom Mechanical Keyboard",
    "description": "75% gasket-mounted aluminum kit",
    "startingPrice": 150.00,
    "endsAt": "2026-12-31T20:00:00Z"
  }'
```

### 3. Place a Bid (Authenticated)
```bash
curl -X POST http://localhost:8080/api/v1/auctions/1/bids \
  -H "Authorization: Bearer <BIDDER_ACCESS_TOKEN>" \
  -H "Content-Type: application/json" \
  -d '{
    "amount": 175.00
  }'
```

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

## Endpoints Reference

| Method | Endpoint | Auth | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/register` | Public | Register user and issue JWT |
| `POST` | `/api/v1/auth/login` | Public | Authenticate user and issue JWT |
| `GET` | `/api/v1/auctions` | Public | Paginated list of active auctions |
| `GET` | `/api/v1/auctions/{id}` | Public | Get auction state, current price, and winner |
| `POST` | `/api/v1/auctions` | Bearer JWT | Create a new auction as the authenticated seller |
| `GET` | `/api/v1/auctions/{auctionId}/bids` | Public | Retrieve chronological bid history |
| `POST` | `/api/v1/auctions/{auctionId}/bids` | Bearer JWT | Submit a higher bid on an active auction |

---

## Testing

The test suite covers unit logic, MVC security/validation slices, concurrent bidding, and end-to-end PostgreSQL integration via **Testcontainers**:

```bash
./mvnw test
```

* **Unit Tests:** Domain validation, scheduler expiration with fixed `Clock`, optimistic lock retry behavior.
* **Web MVC Slice Tests (`@WebMvcTest`):** Endpoint routing, Jakarta Bean Validation error payloads, and Spring Security access rules.
* **Integration & Concurrency Tests (`@Testcontainers`):** Real PostgreSQL 16 container verifying Flyway migrations, end-to-end JWT auth flow (`AuthAndSecurityIt`), and multi-threaded simultaneous bidding (`BidConcurrencyIT`).