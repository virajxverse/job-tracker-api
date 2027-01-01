# Job Tracker API

A REST API for keeping track of job applications. Each user registers, logs in with a JWT and manages only their own applications.

**Stack:** Java 21, Spring Boot 4, Spring Security, Spring Data JPA (Hibernate), Flyway, H2 or PostgreSQL, JUnit 5, Mockito, Maven, Docker.

## Run it

You need JDK 21 or newer. Maven comes with the project (`./mvnw`).

```bash
export JWT_SECRET=$(openssl rand -base64 48)
```

```bash
./mvnw spring-boot:run
```

The API listens on `http://localhost:8080`. Data is kept in an H2 file under `./data`, so there is nothing else to install.

`JWT_SECRET` signs the access tokens. It has no default, and the app refuses to start if it is missing or shorter than 32 bytes. Changing it logs everyone out.

## Try it

**With Postman:** import [`postman_collection.json`](postman_collection.json) and run the requests from top to bottom. The login token is saved for you.

**With curl:** in a second terminal. These commands use [`jq`](https://jqlang.org) to read the token.

Register:

```bash
curl -s -X POST localhost:8080/api/auth/register -H 'Content-Type: application/json' -d '{"email":"asha@example.com","password":"s3cretpass"}'
```

Log in and keep the token:

```bash
TOKEN=$(curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' -d '{"email":"asha@example.com","password":"s3cretpass"}' | jq -r .accessToken)
```

Add an application:

```bash
curl -s -X POST localhost:8080/api/applications -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' -d '{"company":"Acme","role":"Backend Engineer","status":"APPLIED","appliedOn":"2026-01-15","jobUrl":"https://example.com/jobs/1"}'
```

List your applications:

```bash
curl -s localhost:8080/api/applications -H "Authorization: Bearer $TOKEN"
```

## Endpoints

| Method | Path | Needs token | Success | Purpose |
|---|---|---|---|---|
| POST | `/api/auth/register` | no | 201 | Create an account |
| POST | `/api/auth/login` | no | 200 | Get an access token, valid for 60 minutes |
| POST | `/api/applications` | yes | 201 | Add an application |
| GET | `/api/applications` | yes | 200 | List, newest first. Optional `status`, `page`, `size` (max 100) |
| GET | `/api/applications/{id}` | yes | 200 | Read one |
| PUT | `/api/applications/{id}` | yes | 200 | Replace one |
| DELETE | `/api/applications/{id}` | yes | 204 | Remove one |

### Fields of an application

| Field | Required | Rule |
|---|---|---|
| `company` | yes | up to 120 characters |
| `role` | yes | up to 120 characters |
| `status` | yes | `APPLIED`, `INTERVIEWING`, `OFFER`, `REJECTED` or `WITHDRAWN` |
| `appliedOn` | yes | `YYYY-MM-DD`, not in the future |
| `jobUrl` | no | `http` or `https`, up to 500 characters |
| `notes` | no | up to 2000 characters |

### Errors

Errors use the standard problem detail format ([RFC 9457](https://www.rfc-editor.org/rfc/rfc9457)). Validation errors name each field:

```json
{
  "title": "Bad Request",
  "status": 400,
  "detail": "Validation failed",
  "errors": { "company": "must not be blank" }
}
```

A missing or invalid token gets `401` with an empty body and a `WWW-Authenticate` header.

## Architecture

```mermaid
flowchart LR
    client([Client])

    subgraph app [Spring Boot application]
        security["Security filter chain<br/>verifies the JWT"]
        controllers["Controllers<br/>HTTP and validation"]
        services["Services<br/>rules and transactions"]
        repositories["Repositories<br/>Spring Data JPA"]
        errors["ApiExceptionHandler<br/>exceptions to HTTP errors"]
    end

    db[("H2 or PostgreSQL<br/>schema managed by Flyway")]

    client -->|HTTP and JSON| security --> controllers --> services --> repositories --> db
    controllers -.-> errors
    errors -.->|problem detail| client
```

### Login and an authenticated request

```mermaid
sequenceDiagram
    participant C as Client
    participant S as Security filter
    participant A as AuthService
    participant J as JobApplicationService
    participant D as Database

    C->>A: POST /api/auth/login (email, password)
    A->>D: find user by email
    A->>A: check password against BCrypt hash
    A-->>C: JWT signed with HS256, subject = user id

    C->>S: GET /api/applications (Bearer token)
    S->>S: check signature, expiry and issuer
    S->>J: user id from the token
    J->>D: select rows where owner_id = user id
    J-->>C: page of applications
```

### Data model

```mermaid
erDiagram
    users ||--o{ job_applications : owns
    users {
        bigint id PK
        varchar email UK
        varchar password_hash
        timestamptz created_at
    }
    job_applications {
        bigint id PK
        bigint owner_id FK
        varchar company
        varchar role
        varchar status
        date applied_on
        varchar job_url
        varchar notes
        timestamptz created_at
        timestamptz updated_at
    }
```

## Project layout

```
src/main/java/com/jobtracker
├── auth            register, log in, issue tokens
├── jobapplication  the CRUD feature
├── config          security and JWT settings
└── common          exceptions and error responses
src/main/resources/db/migration   SQL run by Flyway
```

Code is grouped by feature, so everything about applications is in one place.

## Design decisions

- **Spring Security's own JWT support, no custom filter.** The OAuth2 resource server module already reads the `Bearer` header and verifies the token. The project only supplies the key and issues tokens. There is less security code to get wrong.
- **HS256 with one shared secret.** One service both signs and verifies, so a key pair would add setup without a benefit. If other services had to verify tokens, RS256 would be the better choice.
- **Stateless, so CSRF protection is off.** The server keeps no session and sets no cookie. A browser never attaches the token on its own.
- **Ownership is part of every query.** `findByIdAndOwnerId` means one user cannot reach another's row. The answer is `404`, not `403`, so ids cannot be probed.
- **Flyway creates the schema, Hibernate only validates it.** Schema changes are reviewable SQL files, and a mismatch stops the app at startup.
- **DTO records at the edges.** Entities are never returned, so the password hash cannot leak and clients cannot set `ownerId`.
- **Passwords are hashed with BCrypt** and limited to 72 bytes, which is all BCrypt reads.

## Tests

```bash
./mvnw test
```

- **Unit tests** (JUnit 5 and Mockito): the two services, with repositories mocked, and the JWT secret check.
- **API tests** (`@SpringBootTest` and MockMvc): the whole application on an in-memory H2 database, covering the login flow, expired and foreign tokens, CRUD, validation and isolation between users.

## PostgreSQL

Point the app at a PostgreSQL database with three variables, then run it as above:

```bash
export DB_URL=jdbc:postgresql://localhost:5432/jobtracker DB_USERNAME=jobtracker DB_PASSWORD=your-password
```

## Docker

API and PostgreSQL together:

```bash
export JWT_SECRET=$(openssl rand -base64 48) DB_PASSWORD=$(openssl rand -hex 16)
```

```bash
docker compose up --build
```

Keep `DB_PASSWORD` between runs: PostgreSQL sets it only when the volume is first created.

The image alone, using H2 inside the container (data is lost with the container):

```bash
docker build -t job-tracker-api .
```

```bash
docker run --rm -p 8080:8080 -e JWT_SECRET="$(openssl rand -base64 48)" job-tracker-api
```

## Known limits

Left out to keep the project small. Each is a reasonable next step.

- No refresh tokens or logout. A token stays valid until it expires.
- No rate limit on login attempts.
- Registering an email that already exists returns `409`, which reveals that the account exists.
- "Not in the future" uses the server's time zone. A UTC server can reject today's date from a client that is ahead of UTC; set `TZ` to change it.
- No HTTPS. A deployment needs a proxy or load balancer that terminates TLS.
- API tests run on H2, not on PostgreSQL. Testcontainers would close that gap.
