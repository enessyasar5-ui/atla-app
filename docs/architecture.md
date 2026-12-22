# Architecture

## Stack

- Spring Boot 4.1
- Spring Web
- Spring Data JPA
- Spring Security
- JWT
- MySQL
- Lombok
- Vite
- React
- TypeScript
- React Leaflet

## Runtime shape

One Spring Boot app. Transport is split into modules (`transport/README.md`), the rest has layers:

- `controller`: HTTP endpoints
- `service`: business rules and orchestration
- `repository`: persistence access
- `entity`: relational model
- `dto`: API request/response contracts
- `security`: JWT auth and request filtering

## Core domains

### Identity and context

- users
- company memberships
- active context switching between `INDIVIDUAL` and `COMPANY`

### Event commerce

- events
- reservations
- payment initialization

### Subscription commerce

- subscription plans
- subscription checkout
- subscription status

### Transport

- driver profiles
- vehicle profiles
- virtual stops
- stop suggestions
- route offers
- ride requests

## Data and demo strategy

The `demo` package creates demo accounts and data, only when `APP_SEED_DEMO_DATA_ENABLED=true`. Tables are managed by Flyway (`src/main/resources/db/migration`).

## Current frontend contract

The repository now includes a committed frontend application under `frontend/`. It consumes the REST API directly, uses the shared design palette from `docs/design-tokens.md`, and renders stop markers plus simple route lines through React Leaflet.
