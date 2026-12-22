<p align="right">
  <strong>English</strong> | <a href="./README.pt-BR.md">Português (BR)</a>
</p>

# Spring Product API

Containerized REST API and web dashboard for product catalog management built with **Java 25 LTS**, **Spring Boot 4.2**, **PostgreSQL 16**, **Flyway**, and **stateless JWT authentication** with role-based access control (`USER` / `ADMIN`).

Designed to be **100% cloud-agnostic**: a single environment-variable contract works identically across local development, Docker Compose, and any Docker-capable cloud provider.

## Features

- **Stateless JWT Authentication & RBAC:** User registration (`POST /api/auth/register`, always assigned `USER` role with BCrypt-hashed passwords), login (`POST /api/auth/login`), and role enforcement (`DELETE` restricted to `ADMIN`).
- **Full Product CRUD:** Paginated listing with sorting and case-insensitive name filter (`GET`), lookup by ID (`GET/{id}`), creation (`POST`), full update (`PUT`), partial update (`PATCH`), and deletion (`DELETE`).
- **Monetary Precision:** Product prices stored as `NUMERIC(12, 2)` in PostgreSQL and handled as `BigDecimal` with Jakarta Bean Validation.
- **Standardized Error Responses:** Unified JSON `ErrorResponse` across controllers (`@RestControllerAdvice`) and Spring Security (`401` / `403`).
- **Versioned Database Migrations:** Managed with Flyway (`V1__init_schema.sql`) and Hibernate `ddl-auto=validate`. Database starts clean with no hardcoded seed accounts.
- **Web Dashboard:** Embedded Thymeleaf UI (`/login` and `/`) with full CRUD, `PUT`/`PATCH`, pagination, search, RBAC feedback, and an HTTP request history log.
- **Production-Ready Docker Image:** Multi-stage build with cached Maven dependencies, non-root runtime user, container-aware JVM memory limit (`-XX:MaxRAMPercentage=75.0`), and built-in `HEALTHCHECK` on `GET /health`.
- **3-Layer Automated Test Suite:** Unit/slice tests (JUnit 5 + Mockito + MockMvc), real PostgreSQL 16 integration tests (Testcontainers), and a Docker Compose end-to-end smoke test script.

## Tech Stack

| Layer | Technology |
|---|---|
| Language & Framework | Java 25 LTS, Spring Boot 4.2.1, Maven |
| Security | Spring Security (stateless), JWT (`jjwt 0.12.6`), BCrypt |
| Persistence | Spring Data JPA, Hibernate (`validate`), PostgreSQL 16, Flyway |
| Frontend | Thymeleaf, vanilla HTML/CSS/JS |
| Containerization | Multi-stage Docker (`eclipse-temurin:25-*-alpine`), Docker Compose |
| Testing | JUnit 5, Mockito, MockMvc, Testcontainers 2 (`postgres:16-alpine`), PowerShell E2E script |

## API Endpoints

| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/health` | Public | Lightweight readiness check (`{"status":"UP"}`) |
| `GET` | `/`, `/login` | Public | Web dashboard and authentication pages |
| `POST` | `/api/auth/register` | Public | Register a new `USER` account (`201 Created`) |
| `POST` | `/api/auth/login` | Public | Authenticate and receive a Bearer JWT (`200 OK`) |
| `GET` | `/api/products` | Authenticated | Paginated list (`?page=0&size=10&sort=id,asc&name=...`) |
| `GET` | `/api/products/{id}` | Authenticated | Fetch a single product by ID (`200 OK` / `404`) |
| `POST` | `/api/products` | Authenticated | Create a product (`201 Created` + `Location` header) |
| `PUT` | `/api/products/{id}` | Authenticated | Replace all fields of a product (`200 OK`) |
| `PATCH` | `/api/products/{id}` | Authenticated | Partially update provided fields (`200 OK`) |
| `DELETE` | `/api/products/{id}` | `ADMIN` | Delete a product (`204 No Content` / `403` for `USER`) |

### Standard Error Format

```json
{
  "timestamp": "2026-12-22T12:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "path": "/api/products",
  "fieldErrors": {
    "price": "Price must be greater than zero"
  }
}
```
*`fieldErrors` is included only for `400` validation failures.*

## Environment Variables

A single canonical contract is used across `application.properties`, `compose.yaml`, `.env.example`, and cloud deployments:

| Variable | Required in Prod | Local Default | Description |
|---|---|---|---|
| `PORT` | No (usually injected by cloud) | `8080` | HTTP server port |
| `DB_URL` | Yes | `jdbc:postgresql://localhost:5432/appdb` | Full JDBC URL (append `?sslmode=require` in cloud) |
| `DB_USER` | Yes | `appuser` | PostgreSQL username |
| `DB_PASSWORD` | Yes | `apppass` | PostgreSQL password |
| `JWT_SECRET` | Yes (>= 32 bytes) | dev default | HMAC-SHA256 signing secret |
| `JWT_EXPIRATION_MINUTES` | No | `60` | JWT validity duration in minutes |

> Never commit real `.env` files or production secrets. Use `.env.example` as a reference.

## Running Locally

### Option A — 100% Docker Compose (no local Java or PostgreSQL required)

```powershell
docker compose up --build -d
```

- Open `http://localhost:8080/login` to register and sign in.
- Check container health: `docker compose ps`
- Stop and clean up: `docker compose down -v`

### Option B — Local Maven / IDE + PostgreSQL Container

1. Start only the PostgreSQL container:
   ```powershell
   docker compose up -d db
   ```
2. Run the application with Maven Wrapper (requires Java 25):
   ```powershell
   .\mvnw.cmd spring-boot:run
   ```

## Promoting a User to `ADMIN`

The database intentionally starts with no pre-seeded accounts. After registering an account, promote it via SQL:

**Using Docker Compose locally:**
```powershell
docker compose exec db psql -U appuser -d appdb -c "UPDATE users SET role = 'ADMIN' WHERE email = 'user@example.com';"
```

**In a managed cloud database (Neon, Supabase, etc.):**
```sql
UPDATE users SET role = 'ADMIN' WHERE email = 'user@example.com';
```

> Since the role is embedded inside the JWT, sign out and sign back in after promotion to receive a token with `ADMIN` permissions.

## Running the Automated Tests

Tests are organized into three serial verification levels:

1. **Fast unit & slice tests (no Docker required):**
   ```powershell
   .\mvnw.cmd test
   ```
2. **Full verification (unit/slice + Testcontainers real PostgreSQL 16 integration tests):**
   ```powershell
   .\mvnw.cmd verify
   ```
3. **End-to-end Docker Compose smoke test** (builds the container image, validates `/health`, auth, full CRUD, `PUT`/`PATCH`, pagination, `403` RBAC, `psql` `ADMIN` promotion, `204` delete, and volume persistence across app container restart):
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\smoke-test.ps1
   ```

## Cloud-Agnostic Deployment Guide

This repository can be deployed unchanged to any Docker hosting provider (**Render**, **Koyeb**, **Railway**, **Fly.io**, etc.) paired with any managed PostgreSQL provider (**Neon**, **Supabase**, **Aiven**, etc.):

1. Create a managed PostgreSQL database and copy its host, port, database name, username, and password.
2. Create a Docker Web Service pointing to this repository's `main` branch and root `Dockerfile`.
3. Configure the environment variables:
    - `DB_URL=jdbc:postgresql://<HOST>:<PORT>/<DATABASE>?sslmode=require`
    - `DB_USER=<USER>`
    - `DB_PASSWORD=<PASSWORD>`
    - `JWT_SECRET=<RANDOM_SECRET_AT_LEAST_32_CHARS>`
      *(Most providers inject `PORT` automatically.)*
4. Set the provider's health check path to `GET /health`.
5. After deployment, verify `/health` returns `{"status":"UP"}`, register your account at `/login`, and optionally promote it to `ADMIN` in your database SQL console.

## Project Structure

```text
spring-product-api/
├── Dockerfile
├── compose.yaml
├── .env.example
├── .dockerignore
├── pom.xml
├── scripts/
│   └── smoke-test.ps1
└── src/
    ├── main/
    │   ├── java/com/joao1paulo/springproductapi/
    │   │   ├── config/          (SecurityConfig, JwtAuthFilter)
    │   │   ├── controller/      (HealthController, AuthController, ProductController, ViewController)
    │   │   ├── dto/             (auth/*, product/*, common/PageResponse)
    │   │   ├── exception/       (GlobalExceptionHandler, ErrorResponse, domain exceptions)
    │   │   ├── model/           (User, Role, Product)
    │   │   ├── repository/      (UserRepository, ProductRepository)
    │   │   └── service/         (AuthService, TokenService, ProductService)
    │   └── resources/
    │       ├── application.properties
    │       ├── db/migration/V1__init_schema.sql
    │       └── templates/       (login.html, index.html)
    └── test/
        └── java/com/joao1paulo/springproductapi/
            ├── support/         (AbstractIntegrationTest)
            ├── controller/      (HealthControllerTest, ViewControllerTest, AuthIT, ProductIT)
            ├── exception/       (GlobalExceptionHandlerTest)
            ├── service/         (TokenServiceTest, AuthServiceTest, ProductServiceTest)
            └── ApplicationIT.java
```