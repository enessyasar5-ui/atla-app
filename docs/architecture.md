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

The application is currently a single Spring Boot service with a clear layered structure:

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

`SocialApplication` seeds a demo company, venue, plans, users, driver, stops, routes, and subscription data on startup. This is useful for investor demos but should eventually move into a dedicated seeded profile or admin tool.

## Current frontend contract

The repository now includes a committed frontend application under `frontend/`. It consumes the REST API directly, uses the shared design palette from `docs/design-tokens.md`, and renders stop markers plus simple route lines through React Leaflet.
