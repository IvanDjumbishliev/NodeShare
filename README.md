# NodeShare

A marketplace for shared computing resources connecting providers with spare capacity to customers seeking affordable hosting, storage, or compute services.

> **Project:** TUES 11V · Ivan Dzhumbishliev · December 2026
>
> **Project status:** V1 backend, PostgreSQL database, and REST API implemented.
>
> V1 exposes the marketplace through a REST API and simulates infrastructure and billing. The web frontend and private Docker runtime adapter are optional extensions.

---

## Table of Contents

- [Overview & Scope](#overview--scope)
- [Architecture](#architecture)
- [OOP & Design Patterns](#oop--design-patterns)
- [Data Model & Concurrency](#data-model--concurrency)
- [REST API & Rental Lifecycle](#rest-api--rental-lifecycle)
- [Tech Stack](#tech-stack)
- [Setup & Running](#setup--running)
- [Local Demo](#local-demo)
- [Testing](#testing)

---

## Overview & Scope

NodeShare coordinates resource discovery, atomic capacity allocation, rental lifecycle management, and simulated prepaid billing. Any registered user can act as both a **provider** (registering nodes and publishing offers) and a **customer** (browsing offers, renting capacity, and terminating rentals).

### Service Catalogue

All service types share a single allocation and rental model; execution behavior differs by service type:

| Service Type | Required Release (V1) | Future / Stretch |
| :--- | :--- | :--- |
| **Container hosting** | Reserve CPU, RAM, and disk; simulated deployment | Approved Docker image in private lab |
| **VPS hosting** | Reserve virtual machine capacity; simulate status | VM provisioning |
| **Cloud storage** | Reserve disk quota; simulate usage | Actual file storage |
| **Compute** | Reserve CPU/RAM capacity; simulate job status | Controlled job execution |

### Core Capabilities

- **User & Role Capabilities:** Register and authenticate users with server-side password hashing and ownership/authorization checks (`F1`).
- **Node & Offer Management:** Register compute nodes and publish, update, or disable resource offers (`F2`).
- **Discovery & Selection:** Browse and filter offers by service type, capacity, and price (`F3`), or pick an offer via a pluggable `AllocationStrategy` (`F4`).
- **Atomic Reservations & Lifecycle:** Reserve capacity atomically, track active rentals, and release capacity idempotently on termination or expiry (`F5`).
- **Simulated Billing:** Calculate fixed-duration prepaid charges from the agreed hourly rate and record virtual ledger transactions (`F6`).
- **Dashboards:** View rental history, remaining node capacity, and simulated node status (`F7`).

---

## Architecture

NodeShare uses a **layered modular monolith** instead of microservices to minimize deployment and debugging overhead while maintaining clear boundaries between domain logic, persistence, and infrastructure adapters.

```mermaid
flowchart TD
    UI["HTTP client<br/>curl, API client, or future web UI"]
    Pres["Presentation Layer<br/>REST controllers, DTOs, validation, authorization"]
    App["Application / Domain Layer<br/>MarketplaceService | RentalService | BillingService<br/>AllocationStrategy | ResourceVector | Rental lifecycle"]
    PersPort["Persistence Port + Adapter<br/>Repository interfaces & Spring Data JPA / Hibernate"]
    InfraPort["Infrastructure Port + Adapter<br/>ComputeProvider interface & SimulatedComputeProvider"]
    DB[("PostgreSQL<br/>Relational data + ACID transactions")]
    Docker["Private Docker Lab (optional)<br/>Approved workloads only"]

    UI -->|HTTP / JSON| Pres
    Pres --> App
    App --> PersPort
    App --> InfraPort
    PersPort --> DB
    InfraPort -.-> Docker
```

### Dependency Rules

- **Controllers** call **application services** and map validated request/response DTOs (JPA entities are never exposed directly in API responses).
- **Services** depend only on **domain types**, **repository interfaces**, and the **`ComputeProvider` port**, wired via constructor injection.
- Business and allocation rules remain strictly independent of the UI and infrastructure implementations.
- **Security note:** Docker is not a sufficient security boundary for untrusted public workloads; the optional Docker adapter is restricted to approved images in a private environment.

---

## OOP & Design Patterns

```mermaid
classDiagram
    class RentalService {
        +reserve(customerId, request) Rental
    }

    class MarketplaceService {
        +recommend(request, strategy) Optional~OfferCandidate~
    }

    class RentalTransactions {
        +reserve(customerId, offerId, request, durationMinutes) Rental
    }

    class AllocationStrategy {
        <<interface>>
        +type() AllocationStrategyType
        +select(candidates, request) Optional~OfferCandidate~
    }

    class CheapestStrategy {
        +type() AllocationStrategyType
        +select(candidates, request) Optional~OfferCandidate~
    }

    class BestFitStrategy {
        +type() AllocationStrategyType
        +select(candidates, request) Optional~OfferCandidate~
    }

    class ComputeProvider {
        <<interface>>
        +provision(rental) InstanceRef
        +release(instanceRef) void
    }

    class SimulatedComputeProvider {
        +provision(rental) InstanceRef
        +release(instanceRef) void
    }

    class DockerComputeProvider {
        <<optional>>
        +provision(rental) InstanceRef
        +release(instanceRef) void
    }

    RentalService --> MarketplaceService
    RentalService --> RentalTransactions
    MarketplaceService --> AllocationStrategy
    RentalTransactions --> ComputeProvider
    AllocationStrategy <|.. CheapestStrategy
    AllocationStrategy <|.. BestFitStrategy
    ComputeProvider <|.. SimulatedComputeProvider
    ComputeProvider <|.. DockerComputeProvider
```

### Pattern Rationale & Code Locations

| Pattern / Principle | Rationale | Package / Location |
| :--- | :--- | :--- |
| **Strategy** (`AllocationStrategy`) | Separates candidate eligibility filtering (`OfferEligibilityPolicy`) from ranking algorithms (`CheapestStrategy` by price, `BestFitStrategy` by remaining capacity). New strategies can be registered and injected without modifying the rental workflow. | `src/main/java/com/nodeshare/domain/allocation/` (`AllocationStrategy`, `AllocationStrategyType`, `AllocationRequest`, `OfferCandidate`, `OfferEligibilityPolicy`, `CheapestStrategy`, `BestFitStrategy`) |
| **Adapter** (`ComputeProvider`) | Decouples rental orchestration from provisioning backends. `SimulatedComputeProvider` returns the same reference for repeated provisioning of an active rental; an optional `DockerComputeProvider` adapts the same contract to a controlled Docker runtime without leaking Docker APIs into the core. | `src/main/java/com/nodeshare/application/port/ComputeProvider.java`<br/>`src/main/java/com/nodeshare/infrastructure/compute/SimulatedComputeProvider.java` |
| **Repository Ports & SOLID** | Isolates storage behind small domain-facing interfaces, separates authentication, allocation, billing, and persistence concerns, and favors constructor injection and composition over deep inheritance. | `src/main/java/com/nodeshare/application/service/` (`AuthService`, `RentalService`, `MarketplaceService`, `BillingService`)<br/>`src/main/java/com/nodeshare/domain/repository/`<br/>`src/main/java/com/nodeshare/infrastructure/persistence/` |
| **Presentation & DTOs** | Handles HTTP routing, request validation, exception mapping, and ownership/authorization checks cleanly at the boundary. | `src/main/java/com/nodeshare/presentation/` (REST controllers, `GlobalExceptionHandler`, `dto/`)<br/>`src/main/java/com/nodeshare/infrastructure/security/SecurityConfig.java` |

---

## Data Model & Concurrency

PostgreSQL stores all marketplace state, with schema constraints and indexes managed by Flyway migrations and mapped via JPA entities.

```mermaid
erDiagram
    users ||--o{ nodes : owns
    users ||--o{ rentals : places
    nodes ||--o{ offers : publishes
    offers ||--o{ rentals : fulfills
    rentals ||--o{ transactions : records
    nodes ||--o{ node_metrics : logs

    users {
        bigint id PK
        string email UK
        string password_hash
        decimal virtual_balance
        boolean is_provider
        boolean is_customer
    }

    nodes {
        bigint id PK
        bigint owner_id FK
        int cpu_units
        int ram_mb
        int disk_gb
        string status
        bigint version
    }

    offers {
        bigint id PK
        bigint node_id FK
        string service_type
        decimal hourly_rate
        int max_cpu
        int max_ram
        int max_disk
        boolean enabled
    }

    rentals {
        bigint id PK
        bigint customer_id FK
        bigint offer_id FK
        int cpu
        int ram
        int disk
        string status
        decimal agreed_rate
        decimal charge
        timestamp starts_at
        timestamp expires_at
        string instance_ref
        timestamp released_at
    }

    transactions {
        bigint id PK
        bigint rental_id FK
        decimal amount
        string type
        timestamp created_at
    }

    node_metrics {
        bigint id PK
        bigint node_id FK
        timestamp recorded_at
        string status
        decimal cpu_load
        int ram_used
    }
```

### Integrity & Concurrency Guarantees

- **Shared Node Capacity:** One node can back multiple offers; active rentals across all offers on a node cannot exceed the node's total capacity.
- **Atomic Reservation:** During rental creation, the service locks the target `nodes` row and customer `users` row in a consistent order, rechecks active allocations and available virtual balance, and inserts the `rentals` row plus debit `transactions` row in a single ACID transaction.
- **Idempotent Release:** On termination or expiry, the node and then the rental are locked so capacity is released at most once.
- **Database Constraints:** Non-negative capacity and price check constraints, positive duration checks, decimal monetary types, `UNIQUE(rental_id, type)` on `transactions`, UTC timestamps, and indexes on rental `(status, expires_at)` and offer `service_type`.

---

## REST API & Rental Lifecycle

### REST API Contract & Auth Guards

`SecurityConfig` configures stateless HS256 JWT authentication. Public endpoints are permitted without a token; all other endpoints require `Authorization: Bearer <accessToken>` and server-side ownership/validation checks.

| Method & Path | Auth | Purpose |
| :--- | :--- | :--- |
| `POST /api/auth/register` | Public | Create an account and return its profile and virtual balance |
| `POST /api/auth/login` | Public | Return `accessToken`, `tokenType`, and `expiresIn` |
| `GET /api/offers` | Public | Browse and filter available offers |
| `GET /api/offers/recommendation` | Public | Preview an offer chosen by an allocation strategy |
| `POST /api/nodes` | Bearer JWT | Register a provider node |
| `GET /api/nodes` | Bearer JWT | List the caller's nodes with status and free capacity |
| `PATCH /api/nodes/{id}` | Bearer JWT | Update the capacity or status of an owned node |
| `POST /api/offers` | Bearer JWT | Publish an offer on an owned node |
| `PATCH /api/offers/{id}` | Bearer JWT | Update or disable an owned offer |
| `POST /api/rentals` | Bearer JWT | Reserve resources and record the prepaid virtual charge |
| `GET /api/rentals` | Bearer JWT | List the caller's rentals |
| `POST /api/rentals/{id}/terminate` | Bearer JWT | Terminate an owned rental and release capacity |

The API returns `201` on creation, `400` for invalid input, `401` for missing or invalid credentials, `403` when the caller lacks permission, `404` for missing resources, and `409` for conflicts such as duplicate email, insufficient capacity, or insufficient balance.

### Node Updates

Node updates accept any combination of `cpuUnits`, `ramMb`, `diskGb`, and `status`.
Setting the node to `OFFLINE` removes its offers from discovery and blocks new reservations.
Existing rentals continue until termination or expiry. Capacity cannot be reduced below active
allocations or the limits of enabled offers.

### Rental State Machine

```mermaid
stateDiagram-v2
    [*] --> ACTIVE : Request validated, capacity & balance committed
    ACTIVE --> TERMINATED : Customer terminates (idempotent)
    ACTIVE --> EXPIRED : Duration elapsed
```

- `REQUESTED` and `REJECTED` are **transient** pre-persistence outcomes, not stored `RentalStatus` values (`RentalStatus` and the `rentals` table only persist `ACTIVE`, `TERMINATED`, and `EXPIRED`).
- Requests that fail validation or capacity/balance checks are rejected (`400`/`409`) before any `rentals` row is inserted, so they never reserve capacity or deduct virtual balance.
- Valid reservations are persisted directly as `ACTIVE` and provisioned via `ComputeProvider`.
- Fixed-duration virtual charges are prepaid in full; early termination releases capacity immediately without a refund in V1.

---

## Tech Stack

- **Language & Framework:** Java 21, Spring Boot, Spring Web, Spring Security, Spring Data JPA / Hibernate
- **Database & Migrations:** PostgreSQL, Flyway
- **Build & Testing:** Maven Wrapper (`./mvnw`), JUnit 5, Mockito
- **Containers & CI:** Docker Compose, GitHub Actions
- **Optional client:** A frontend can use the same REST API

---

## Setup & Running

### Prerequisites

- Docker & Docker Compose (for containerized app + PostgreSQL 16 startup and Testcontainers `*IT` verification)
- Java 21+ (compiled targeting Java 21 via `--release 21`; verified on JDK 21–25 with `./mvnw`)

### Configuration and startup

Copy [`.env.example`](.env.example) to `.env` and replace `POSTGRES_PASSWORD`, `DB_PASSWORD`, and `JWT_SECRET` with local values. Use the same database password for both database variables. Generate a local secret with `openssl rand -hex 32`. The app requires a JWT secret of at least 32 UTF-8 bytes.

```bash
cp .env.example .env
# Edit .env to replace its placeholder secrets.
docker compose up --build
```

Compose starts PostgreSQL, waits for its health check, and starts the app. Flyway applies the schema on startup. The API is ready when the app logs `Started NodeShareApplication`. It listens on the host's `SERVER_PORT` (default `8080`). PostgreSQL uses `POSTGRES_HOST_PORT` (default `5433`).

Signup credit defaults to zero. The sample `.env` explicitly sets `NODESHARE_BILLING_SIGNUP_CREDIT=100.00` so users can try virtual rentals in a local demo.

### Build Locally with Maven Wrapper

```bash
./mvnw clean package
```

---

## Local Demo

Run the following Bash commands with `curl` and `jq` after starting the stack with the sample signup credit. The account acts as a provider and a customer.

```bash
set -euo pipefail

API=http://localhost:8080/api
EMAIL="demo-$(date +%s)@nodeshare.local"
CREDENTIALS=$(jq -n --arg email "$EMAIL" --arg password 'DemoPassword123!' \
  '{email: $email, password: $password}')

curl -fsS "$API/auth/register" -H 'Content-Type: application/json' -d "$CREDENTIALS" | jq
TOKEN=$(curl -fsS "$API/auth/login" -H 'Content-Type: application/json' -d "$CREDENTIALS" \
  | jq -er '.accessToken')
AUTH="Authorization: Bearer $TOKEN"

NODE_ID=$(curl -fsS "$API/nodes" -H "$AUTH" -H 'Content-Type: application/json' \
  -d '{"cpuUnits":8,"ramMb":16384,"diskGb":200}' | jq -er '.id')

OFFER_ID=$(jq -n --argjson nodeId "$NODE_ID" \
  '{nodeId: $nodeId, serviceType: "CONTAINER", hourlyRate: 2.50, maxCpu: 4, maxRamMb: 8192, maxDiskGb: 100}' \
  | curl -fsS "$API/offers" -H "$AUTH" -H 'Content-Type: application/json' -d @- | jq -er '.id')

curl -fsS "$API/offers?serviceType=CONTAINER" | jq
curl -fsS "$API/offers/recommendation?serviceType=CONTAINER&cpu=2&ramMb=2048&diskGb=20&strategy=CHEAPEST" | jq

RENTAL_ID=$(jq -n --argjson offerId "$OFFER_ID" \
  '{offerId: $offerId, serviceType: "CONTAINER", cpu: 2, ramMb: 2048, diskGb: 20, durationMinutes: 60}' \
  | curl -fsS "$API/rentals" -H "$AUTH" -H 'Content-Type: application/json' -d @- | jq -er '.id')

curl -fsS "$API/rentals" -H "$AUTH" | jq
curl -fsS -X POST "$API/rentals/$RENTAL_ID/terminate" -H "$AUTH" | jq
curl -fsS "$API/nodes" -H "$AUTH" | jq
```

To let the server choose the offer, send `"strategy": "CHEAPEST"` or `"strategy": "BEST_FIT"` in place of `offerId` when creating a rental.

---

## Testing

Run fast unit and ArchUnit architecture tests via Maven Surefire (`**/*Test.java`, `**/*Tests.java`, excluding `*IT.java`; no Docker or database required):

```bash
./mvnw test
```

Run the full verification suite, including Surefire unit tests and Failsafe `*IT` integration tests against a live Testcontainers PostgreSQL 16 instance (requires Docker):

```bash
./mvnw verify
```

### Continuous Integration (GitHub Actions)

The [`.github/workflows/verify.yml`](.github/workflows/verify.yml) workflow runs `./mvnw -B -ntp verify` on `push` to `main` and on `pull_request` using `ubuntu-latest` and Temurin Java 21.

### Verification Scenarios

| Scenario | Expected Result |
| :--- | :--- |
| Valid reservation | Rental created as `ACTIVE`; node capacity and virtual balance updated |
| Insufficient resources or funds | Rejected (`409`); no partial reservation or debit |
| Concurrent reservations | Total allocated resources never exceed node capacity |
| Duplicate termination or expiry | Capacity released exactly once; no duplicate charge |
| Invalid price or duration | Validation error (`400`) |
| Unauthorized offer modification | Access denied (`403`) |
| Allocation strategy selection | Eligible nodes ranked accurately; empty candidate set handled cleanly |
