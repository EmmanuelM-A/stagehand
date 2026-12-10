# Stagehand

> 🚧 **Work in progress.** The backend is functional end to end; the frontend, admin features and deployment are next. See [Status](#status).

Stagehand is a backend platform for running multi-step file-processing workflows asynchronously. A user uploads a CSV, defines a workflow as an ordered list of steps (validate, transform, generate a report, notify), and starts a run. The steps execute in the background on a separate worker service, with retries, a dead letter queue for unrecoverable jobs, and live progress pushed to the client over Server-Sent Events.

It's aimed at the kind of work that usually lives in cron jobs and ad-hoc scripts: CSV imports, batch transformations and scheduled reports. In those setups failures are silent and nobody knows a job stalled until someone complains.

## Tech Stack

- **Java 17**, **Spring Boot 4** (Web, Security, Data JPA, AMQP, Data Redis, Mail, Validation)
- **PostgreSQL 16** with **Flyway** migrations
- **RabbitMQ** for job queues, with retry/backoff and a dead letter queue
- **Redis** for distributed job locks and pub/sub of execution events
- **S3 / MinIO** for uploaded files and generated reports (AWS SDK v2)
- **JWT** auth (jjwt) with HttpOnly refresh-token cookies
- **JUnit 5**, **Mockito** and **Testcontainers** for unit, integration and end-to-end tests
- **GitHub Actions** CI with Checkstyle, SpotBugs + FindSecBugs and OWASP Dependency-Check
- **Docker Compose** for the local stack, with **Mailpit** for capturing email

## Architecture

```
            ┌──────────────────────┐   job messages   ┌──────────────────────┐
 client ───►│     api-gateway      │ ───────────────► │    worker-service    │
   ▲        │ auth · workflows ·   │    RabbitMQ      │ step handlers ·      │
   │  SSE   │ files · executions   │                  │ retries · DLQ        │
   └────────│                      │ ◄─────────────── │                      │
            └──────────┬───────────┘  Redis pub/sub   └──────────┬───────────┘
                       │              (exec events)              │
                       └──────────► PostgreSQL · Redis · S3 ◄────┘
```

The project is a Maven multi-module build:

| Module | Responsibility |
|---|---|
| `api-gateway` | REST API: authentication, workflow definitions, file upload/download, starting, cancelling and retrying runs, and the SSE progress stream. Owns the database schema (Flyway). |
| `worker-service` | Consumes job messages, takes a Redis lock per job, runs the step and records the result, then publishes the next step. Sends emails for NOTIFY steps and failed runs. |
| `shared` | Contracts used by both services: message types, queue/channel names, step types and their typed configs. |

### How a run executes

1. The gateway creates a `PENDING` job for each step and, after the transaction commits, publishes the first job to RabbitMQ.
2. A worker consumes it, acquires a Redis lock so no two workers process the same job, and runs the matching step handler.
3. On success, the worker records the output and publishes the next step. On failure, it retries with exponential backoff. Past the retry limit, the job goes to the dead letter queue, the run is marked `FAILED`, and the owner gets an email.
4. Every status change is published over Redis pub/sub. Whichever gateway instance holds the client's SSE connection forwards it. A client that connects mid-run first receives a snapshot from Postgres.

### Step types

| Step | What it does |
|---|---|
| `VALIDATE` | Checks required columns, numeric columns and a max row count |
| `TRANSFORM` | Applies operations in order: `trim`, `renameColumn`, `filterRows`, `selectColumns` |
| `GENERATE_REPORT` | Groups rows by a column and sums numeric columns into a report file |
| `NOTIFY` | Emails the workflow owner with a link to the report |

Step configs are typed records validated when a workflow is created, so a bad config is rejected with a 400 instead of failing mid-run.

## API

All endpoints are under `/api/v1`. Everything except register, login and refresh requires a bearer token.

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/auth/register` | Create an account |
| POST | `/auth/login` | Get an access token (refresh token is set as an HttpOnly cookie) |
| POST | `/auth/refresh-token` | Exchange the refresh cookie for a new access token |
| POST | `/auth/logout` | Revoke the refresh token |
| GET | `/auth/me` | Get the logged-in user |
| POST | `/workflows` | Create a workflow with its steps |
| GET | `/workflows` | List your workflows (paged) |
| GET | `/workflows/{id}` | Get a workflow |
| GET | `/workflows/{id}/steps` | Get a workflow's steps (paged) |
| GET | `/workflows/{id}/all-steps` | Get all of a workflow's steps |
| PATCH | `/workflows/{id}` | Rename a workflow (needs the current `version`) |
| PUT | `/workflows/{id}/steps` | Replace a workflow's steps (needs the current `version`; removed steps are archived) |
| DELETE | `/workflows/{id}` | Delete a workflow |
| POST | `/workflows/{id}/executions` | Start a run, optionally with an input file |
| GET | `/workflows/{id}/executions` | Run history for a workflow |
| GET | `/executions/{id}` | Run status |
| GET | `/executions/{id}/jobs` | Per-step job status |
| GET | `/executions/{id}/stream` | Live progress (Server-Sent Events) |
| POST | `/executions/{id}/cancel` | Cancel a run |
| POST | `/executions/{id}/retry` | Retry a failed run from the failed step |
| POST | `/files` | Upload a file (multipart) |
| GET | `/files` | List your files |
| GET | `/files/{id}` | File metadata |
| GET | `/files/{id}/download` | Presigned download URL |

Responses use one shape: `data` on success, `error` (with `code` and `message`) on failure.

## Running Locally

**Prerequisites:** JDK 17+, Docker.

1. Start the backing services:

   ```bash
   docker compose up -d
   ```

2. Create the `stagehand-files` bucket in the MinIO console at http://localhost:9001 (login `stagehand` / `stagehand123`).

3. Copy `.env.example` to `.env` and set `ACCESS_TOKEN_SECRET` and `REFRESH_TOKEN_SECRET` (at least 32 characters each, e.g. `openssl rand -base64 32`). The gateway reads `.env` from the repo root, whether it runs from the root or from `api-gateway/`. The AWS SDK reads `AWS_ACCESS_KEY_ID` and `AWS_SECRET_ACCESS_KEY` from real environment variables, so export those in your shell or run configuration.

4. Build, then start both services. Start the gateway first: it runs the Flyway migrations, and the worker only validates the schema.

   ```bash
   ./mvnw clean install -DskipTests
   ./mvnw -pl api-gateway spring-boot:run
   ./mvnw -pl worker-service spring-boot:run
   ```

The API runs on http://localhost:8080. Emails sent by the worker show up in Mailpit at http://localhost:8025, and the RabbitMQ management UI is at http://localhost:15672.

## Testing

```bash
./mvnw test -Punit-tests          # fast, no Docker needed
./mvnw test -Pintegration-tests   # Testcontainers: Postgres, RabbitMQ, Redis, MinIO
./mvnw test -Pe2e-tests           # full HTTP flows against real containers
```

CI runs the build, static analysis and unit tests on every push. Integration tests, end-to-end tests and the OWASP dependency scan run on `main` and on pull requests into it.

To run the dependency scan locally, set an [NVD API key](https://nvd.nist.gov/developers/request-an-api-key) in `NVD_API_KEY`, then:

```bash
./mvnw verify -DskipTests -Pdependency-check
```

See [DEVELOPMENT.md](DEVELOPMENT.md) for day-to-day build commands and troubleshooting notes.

## Status

- [x] Project setup, CI and local Docker stack
- [x] Database schema and migrations
- [x] Authentication (JWT access tokens, rotating refresh tokens with reuse detection)
- [x] Workflow definitions with typed, validated step configs
- [x] Queue and worker setup: retries, backoff, DLQ, distributed locks
- [x] Execution engine: start, cancel, retry, history
- [x] File storage and the data step handlers
- [x] Live progress over SSE, and email notifications
- [ ] Frontend (React / Next.js)
- [ ] Admin endpoints and rate limiting
- [ ] Full-journey test coverage
- [ ] Dockerfiles and deployment
