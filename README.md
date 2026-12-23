# Atla!

**You drive to work anyway. Somebody near you goes the same way.** Atla brings the two together, for people who work in İzmir. It isn't a taxi: the driver makes the trip anyway, and nobody drives for a living here.

Status: working prototype, no real users yet. There is no real payment and no SMS provider, and the app says so where it matters.

| Find a driver | In the car: plate and PIN | The driver chooses a road |
|---|---|---|
| ![A list of drivers, with the walk to each](docs/images/find-a-driver.png) | ![The accepted ride with the car, the plate and the PIN](docs/images/accepted-ride.png) | ![Three roads to work, one is recommended](docs/images/driver-chooses-a-road.png) |

The people and the plate are made up. The pictures come from the automatic tests, where the map is empty.

## What it does

- **Find a ride.** The app compares your way with the drivers on the road, and shows where to get in and how far you walk.
- **A safe place to get in.** Never on a motorway, a ramp, a bridge or in a tunnel. A bus stop comes first. You can also choose your own place, and the app checks it.
- **Get into the right car.** You have a PIN, the driver types it in. You can share your trip with somebody you trust.
- **Companies.** Employees join with an invite code. Company rides are only for colleagues.
- **Events.** Reserve a place and go there together.
- **Atla points.** Drivers earn them for passengers and spend them at partner venues. They never become money.

## How it's built

Java 21, Spring Boot 4.1, MySQL and Flyway in the backend. React and TypeScript in the frontend. Live positions go over WebSocket.

It's one app with clear modules. Each module has one interface, its own tables and a half-page README, and a test checks the borders. The idea: if a module doesn't work, I delete it and write it again, and the tests tell me when it's right.

- [ARCHITECTURE.md](ARCHITECTURE.md): how the code is built, and what is still weak
- [docs/decisions](docs/decisions/README.md): the big choices and why
- [docs/reports](docs/reports/README.md): four short pages for people: safety, mistakes I closed, and what is still missing
- [docs/features](docs/features/README.md): every feature on one page, with its contract
- [docs/testing.md](docs/testing.md): the tests (Turkish)
- [AGENTS.md](AGENTS.md): the rules for AI assistants, in one file

On every push, CI runs the unit tests, the integration tests with a real MySQL, 55 scenarios of the screens, browser tests and four security scans. Once a week it breaks the code on purpose, to see if the tests notice.

## Run it

You need Java 21, Node 24 and MySQL 8.

1. Copy `.env.example` to `.env` and set `APP_DB_PASSWORD` and `APP_JWT_SECRET` (`python scripts/generate-jwt-secret.py` makes one).
2. For demo data, set `APP_SEED_DEMO_DATA_ENABLED=true` and `APP_SEED_TRANSPORT_DEMO_ENABLED=true`. Only for local use: the password of these accounts is `123456`.
3. Start the backend (Windows PowerShell):

   ```powershell
   .\scripts\run-backend.ps1
   ```

4. Start the frontend:

   ```powershell
   cd frontend
   npm install
   npm run dev
   ```

5. Open `http://localhost:5173` and sign in as `demo@ornek-sirket.example` or `driver800@ornek-sirket.example`.

The app also works without a Google key. The routes are then only a straight line.

With Docker: build the backend jar and the frontend first, then run `docker compose up -d --build` and open `http://localhost:8088`.

## Who made this

Atla is my project. [onurtamer](https://github.com/onurtamer) wrote important parts of the backend security. I work with an AI assistant (Claude Code), and the reports say what it did.

The bus stops come from the open data portal of the İzmir Metropolitan Municipality.
