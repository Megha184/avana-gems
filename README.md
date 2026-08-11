<<<<<<< HEAD
# Avna Gems

D2C crystals e-commerce. Spring Boot backend (`backend/`), React frontend (`frontend/`).

## Local development

1. `docker compose up -d` — starts PostgreSQL on :5432
2. `export AVNA_JWT_SECRET=$(openssl rand -base64 64 | tr -d '\n')`
3. `cd backend && ./mvnw spring-boot:run` — API on :8080
4. `cd frontend && npm run dev` — UI on :5173 (proxies /api to :8080)

### Requirements

- JDK 17 is required to build/run the backend. The shell default may be JDK 8, so
  set `JAVA_HOME` explicitly when invoking Maven, e.g.
  `JAVA_HOME=/opt/homebrew/opt/openjdk@17 ./mvnw spring-boot:run`.
- `AVNA_JWT_SECRET` must be set (see step 2 above) before starting the backend —
  there is no default in `application.yml`.

## Tests

- Backend: `cd backend && ./mvnw test` (requires Docker for Testcontainers)
- Frontend: `cd frontend && npm test`

### Running the backend tests on Colima

This project's Testcontainers-based backend tests were developed and are run
against [Colima](https://github.com/abiosoft/colima) rather than Docker Desktop.
To run them on a machine set up this way:

1. Create `~/.testcontainers.properties` containing:

   ```
   docker.host=unix:///Users/megha/.colima/default/docker.sock
   ```

2. Run the tests with the Colima docker socket override and JDK 17:

   ```bash
   cd backend && JAVA_HOME=/opt/homebrew/opt/openjdk@17 TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock ./mvnw test
   ```

Notes:

- `backend/pom.xml` already pins the `docker-java` client to `api.version=1.43`,
  because it otherwise defaults to Docker API 1.32, which modern Docker daemons
  (including Colima) reject.
- Integration tests (`*IT`) run with one JVM fork per test class
  (`reuseForks=false`), so each integration test class gets its own
  Testcontainers-managed Postgres instance.

## Design

See `docs/specs/2026-07-15-avna-gems-ecommerce-design.md`.
=======
# avana-gems
Crystals Website
>>>>>>> origin/master
