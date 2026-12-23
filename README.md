# NodeShare

A marketplace for shared computing resources connecting providers with spare capacity to customers seeking affordable hosting, storage, or compute services.

> **Project Status:** Plan phase (TUES 11V — Ivan Dzhumbishliev, December 2026).  
> The required release implements a working marketplace with simulated infrastructure and virtual billing. A private Docker lab adapter is a stretch goal; public hosting, real payments, and arbitrary untrusted workloads are out of scope.

---

## Table of Contents

- [Overview & Scope](#overview--scope)
- [Architecture](#architecture)
- [OOP & Design Patterns](#oop--design-patterns)
- [Data Model & Concurrency](#data-model--concurrency)
- [REST API & Rental Lifecycle](#rest-api--rental-lifecycle)
- [Tech Stack](#tech-stack)
- [Setup & Running](#setup--running)
- [Testing](#testing)
- [Project Phases](#project-phases)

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
    UI["Web UI<br/>(React / TypeScript or server-rendered UI - provisional)"]
    Pres["Presentation Layer<br/>REST controllers, DTOs, validation, authorization"]
    App["Application / Domain Layer<br/>MarketplaceService | RentalService | BillingService<br/>AllocationStrategy | ResourceVector | Rental lifecycle"]
    PersPort["Persistence Port + Adapter<br/>Repository interfaces & Spring Data JPA / Hibernate"]
    InfraPort["Infrastructure Port + Adapter<br/>ComputeProvider interface & SimulatedComputeProvider"]
    DB[("PostgreSQL<br/>Relational data + ACID transactions")]
    Docker["Private Docker Lab (optional)<br/>Approved workloads only"]

    UI -->|HTTPS / JSON| Pres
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
        -AllocationStrategy allocation
        -ComputeProvider provider
        +create(request) Rental
    }

    class AllocationStrategy {
        <<interface>>
        +select(candidates, request) Node
    }

    class CheapestStrategy {
        +select(candidates, request) Node
    }

    class BestFitStrategy {
        +select(candidates, request) Node
    }

    class ComputeProvider {
        <<interface>>
        +provision(rental) InstanceRef
        +release(instance) void
    }

    class SimulatedComputeProvider {
        +provision(rental) InstanceRef
        +release(instance) void
    }

    class DockerComputeProvider {
        <<optional>>
        +provision(rental) InstanceRef
        +release(instance) void
    }

    RentalService --> AllocationStrategy
    RentalService --> ComputeProvider
    AllocationStrategy <|.. CheapestStrategy
    AllocationStrategy <|.. BestFitStrategy
    ComputeProvider <|.. SimulatedComputeProvider
    ComputeProvider <|.. DockerComputeProvider
```

### Pattern Rationale & Planned Code Locations

| Pattern / Principle | Rationale | Planned Package / Location |
| :--- | :--- | :--- |
| **Strategy** (`AllocationStrategy`) | Separates candidate eligibility filtering from ranking algorithms (`CheapestStrategy` by price, `BestFitStrategy` by remaining capacity). New strategies can be registered and injected without modifying the rental workflow. | `src/main/java/com/nodeshare/domain/allocation/` (`AllocationStrategy`, `CheapestStrategy`, `BestFitStrategy`) |
| **Adapter** (`ComputeProvider`) | Decouples rental orchestration from provisioning backends. `SimulatedComputeProvider` provides deterministic behavior for repeatable tests; an optional `DockerComputeProvider` adapts the same contract to a controlled Docker runtime without leaking Docker APIs into the core. | `src/main/java/com/nodeshare/application/port/ComputeProvider.java`<br/>`src/main/java/com/nodeshare/infrastructure/compute/` |
| **Repository Ports & SOLID** | Isolates storage behind small domain-facing interfaces, separates allocation, billing, and persistence concerns, and favors constructor injection and composition over deep inheritance. | `src/main/java/com/nodeshare/application/service/` (`RentalService`, `MarketplaceService`, `BillingService`)<br/>`src/main/java/com/nodeshare/domain/repository/`<br/>`src/main/java/com/nodeshare/infrastructure/persistence/` |
| **Presentation & DTOs** | Handles HTTP routing, request validation, and ownership/authorization checks cleanly at the boundary. | `src/main/java/com/nodeshare/presentation/` |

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
- **Idempotent Release:** On termination or expiry, the `rentals` row is locked so capacity is released at most once and duplicate charges or refunds cannot occur.
- **Database Constraints:** Non-negative capacity and price check constraints, positive duration checks, decimal monetary types, `UNIQUE(rental_id, type)` on `transactions`, UTC timestamps, and indexes on rental `(status, expires_at)` and offer `service_type`.

---

## REST API & Rental Lifecycle

### Initial API Contract

Authenticated endpoints enforce server-side ownership checks and DTO validation.

| Method & Path | Purpose |
| :--- | :--- |
| `POST /api/auth/register` | Create a new user account |
| `POST /api/auth/login` | Authenticate user |
| `POST /api/nodes` | Register a provider compute node |
| `POST /api/offers` | Publish a resource offer for an owned node |
| `GET /api/offers` | Browse and filter available offers |
| `PATCH /api/offers/{id}` | Update or disable an owned offer |
| `POST /api/rentals` | Reserve resources and record prepaid virtual charge |
| `GET /api/rentals` | List the authenticated user's rentals |
| `POST /api/rentals/{id}/terminate` | Terminate an owned rental and release capacity |

**HTTP Status Codes:** `201` on creation, `400` on invalid input, `401`/`403` on authentication or authorization failures, `404` on missing resources, and `409` on capacity or virtual balance conflicts.

### Rental State Machine

```mermaid
stateDiagram-v2
    [*] --> REQUESTED
    REQUESTED --> ACTIVE : Capacity & balance validated
    REQUESTED --> REJECTED : Insufficient capacity / funds or invalid node
    ACTIVE --> TERMINATED : Customer terminates (idempotent)
    ACTIVE --> EXPIRED : Duration elapsed
```

- In the simulator, valid reservations transition immediately to `ACTIVE`.
- `REJECTED` requests never reserve capacity or deduct virtual balance.
- Fixed-duration virtual charges are prepaid in full; early termination releases capacity immediately without a refund in V1.

---

## Tech Stack

- **Language & Framework:** Java 21, Spring Boot, Spring Web, Spring Security, Spring Data JPA / Hibernate
- **Database & Migrations:** PostgreSQL, Flyway
- **Build & Testing:** Maven Wrapper (`./mvnw`), JUnit 5, Mockito
- **Containers & CI:** Docker Compose, GitHub Actions
- **Frontend (Provisional):** React / TypeScript or server-rendered UI (REST API prioritized first)

---

## Setup & Running

### Prerequisites

- Docker & Docker Compose (for containerized app + PostgreSQL 16 startup and Testcontainers `*IT` verification)
- Java 21+ (compiled targeting Java 21 via `--release 21`; verified on JDK 21–25 with `./mvnw`)

### Configuration

Secrets and environment-specific settings must be supplied via environment variables (never committed to Git). Copy [`.env.example`](.env.example) to `.env` (excluded via `.gitignore`) and set local values before running:

```bash
cp .env.example .env
```

Key variables in `.env`:

```bash
POSTGRES_DB=nodeshare
POSTGRES_USER=nodeshare
POSTGRES_PASSWORD=change_me_locally
POSTGRES_HOST_PORT=5433
JWT_SECRET=replace_with_a_strong_local_secret_min_32_bytes
SERVER_PORT=8080
```

> `JWT_SECRET` must be at least **32 UTF-8 bytes** for HMAC-SHA256 (`HS256`) signing. PostgreSQL maps to host port `5433` by default (`POSTGRES_HOST_PORT`) to avoid colliding with a host PostgreSQL instance on `5432`.

### Run with Docker Compose

Build the multi-stage container image, start PostgreSQL `16-alpine` with healthchecks, apply Flyway migrations (`V1__init_schema.sql`), and boot the Spring Boot application from a fresh clone:

```bash
cp .env.example .env
docker compose up --build
```

Once healthy, the REST API listens on `http://localhost:8080` (or `SERVER_PORT`).

### Build Locally with Maven Wrapper

```bash
./mvnw clean package
```

---

## Testing

Run fast unit and ArchUnit architecture tests (no Docker or database required):

```bash
./mvnw test
```

Run the full verification suite, including Failsafe `*IT` integration tests against a live Testcontainers PostgreSQL 16 instance:

```bash
./mvnw verify
```

### Planned Verification Scenarios

| Scenario | Expected Result |
| :--- | :--- |
| Valid reservation | Rental created as `ACTIVE`; node capacity and virtual balance updated |
| Insufficient resources or funds | Rejected (`409`); no partial reservation or debit |
| Concurrent reservations | Total allocated resources never exceed node capacity |
| Duplicate termination or expiry | Capacity released exactly once; no duplicate charge |
| Invalid price or duration | Validation error (`400`) |
| Unauthorized offer modification | Access denied (`403`) |
| Allocation strategy selection | Eligible nodes ranked accurately; empty candidate set handled cleanly |

---

## Project Phases

1. **Plan:** Requirements, architecture & UML diagrams, database schema, API contract, repository setup
2. **Code:** Java domain model, allocation strategies, `RentalService`, REST controllers, JPA persistence & Flyway migrations
3. **Build:** Reproducible Docker Compose setup and environment configuration
4. **Test:** JUnit/Mockito unit tests, PostgreSQL integration tests, concurrency tests
5. **Release:** GitHub Actions CI build/test pipeline, private demonstration, final documentation
