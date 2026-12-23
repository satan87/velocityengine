# Velocity Engine

A Spring Boot service that accepts or declines attempts to load funds into customer accounts,
following the Venn back-end home task: at most **$5,000 per day**, **$20,000 per week** and
**3 loads per day** per customer, with duplicate load ids ignored.

Loads can be sent three ways: as a file (one JSON load per line, the home task format), one at a
time, or as a JSON list. The home task input file produces exactly the expected output file:
this is checked by an integration test (`LOAD_HOME_TASK_FULL_FILE`, 1,000 input lines, 999 output lines).

## Contents

- [Requirements](#requirements)
- [Run the tests](#run-the-tests)
- [Run the application](#run-the-application)
- [API](#api)
- [Business rules and interpretations](#business-rules-and-interpretations)
- [Design](#design)
- [Testing approach](#testing-approach)
- [Possible improvements](#possible-improvements)
- [Use of AI](#use-of-ai)

## Requirements

- **Java 25**
- **Docker**, running: the integration tests start PostgreSQL 17 with Testcontainers, and the
  application needs a PostgreSQL database when run locally
- Maven is not needed: use the included wrapper (`./mvnw`)

Stack: Spring Boot 4.1, Spring Data JPA (Hibernate), Flyway, PostgreSQL, Lombok, JUnit 5,
Mockito, AssertJ, Testcontainers.

## Run the tests

```bash
./mvnw verify
```

This runs the unit tests (no Spring context, no database) and the integration tests (full
application against a Testcontainers PostgreSQL). Docker must be running.

The integration test that replays the home task files is the `LOAD_HOME_TASK_FULL_FILE` scenario of
`FileImportIntegrationTest`; its input and expected output are under
`src/test/resources/integration-test/LOAD_HOME_TASK_FULL_FILE/`.

## Run the application

Start a PostgreSQL database (the default connection settings match this command):

```bash
docker run -d --name velocityengine-db \
  -e POSTGRES_DB=velocityengine -e POSTGRES_USER=velocity -e POSTGRES_PASSWORD=velocity \
  -p 5432:5432 postgres:17-alpine
```

Then start the application. Flyway creates the schema and the default limit profile on startup:

```bash
./mvnw spring-boot:run
```

Every API call needs the `X-Api-Key` header. Locally the key is `local-dev-key-not-a-secret`
(set in `application.properties`; it is not a secret).

```bash
# The home task file, one JSON response per line
curl -s -H "X-Api-Key: local-dev-key-not-a-secret" \
  -F "file=@input.txt" http://localhost:8080/api/file/file-import

# One load
curl -s -H "X-Api-Key: local-dev-key-not-a-secret" -H "Content-Type: application/json" \
  -d '{"id":"15887","customer_id":"528","load_amount":"$3318.47","time":"2000-01-01T00:00:00Z"}' \
  http://localhost:8080/api/load

# A list of loads, in chronological order
curl -s -H "X-Api-Key: local-dev-key-not-a-secret" -H "Content-Type: application/json" \
  -d '[{"id":"1","customer_id":"528","load_amount":"$100.00","time":"2000-01-01T00:00:00Z"},
       {"id":"2","customer_id":"528","load_amount":"$200.00","time":"2000-01-01T01:00:00Z"}]' \
  http://localhost:8080/api/loads
```

### Configuration

| Setting | Default | Notes |
| --- | --- | --- |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | `jdbc:postgresql://localhost:5432/velocityengine`, `velocity`, `velocity` | Environment variables |
| `velocityengine.api-key.value` | `local-dev-key-not-a-secret` | With the `prod` profile it comes from the `VELOCITYENGINE_API_KEY` environment variable; the application does not start without it |
| `velocityengine.api-key.protected-path-prefixes` | `/api/` | Paths that require the key |
| `velocityengine.request-log.included-path-prefixes` | `/api/` | Paths recorded in `inbound_request_log` |
| `velocityengine.request-log.excluded-path-prefixes` | none | Optional exclusions |
| `velocityengine.load-list.maximum-loads` | `1000` | Maximum loads in one call to `/api/loads` |

Production: `SPRING_PROFILES_ACTIVE=prod`, `VELOCITYENGINE_API_KEY=<key>` and the `DB_*` variables.
The `prod` profile also runs the Flyway scripts in `db/migration/prod-only` (empty for now).

## API

All endpoints require `X-Api-Key`. A missing or wrong key gets **401 with an empty body**: nothing
tells the caller whether the path exists or what is missing. Errors are returned as RFC 9457
problem details (`application/problem+json`).

Every response carries `trace_id` and `span_id` headers. A caller can send its own `trace_id`
header to follow a request across systems.

| Endpoint | Body | Responses |
| --- | --- | --- |
| `POST /api/file/file-import` | `multipart/form-data`, part `file`: one JSON load per line | `200` NDJSON, one line per decided load, in input order. Duplicates and invalid lines get no line; invalid lines are logged with their line number and counted in `file_import.error_count` |
| `POST /api/load` | One JSON load | `200` `{"id":…,"customer_id":…,"accepted":true\|false}` · `204` ignored duplicate · `400` invalid load |
| `POST /api/loads` | JSON array of loads, in chronological order | `200` array of decisions, in input order, duplicates omitted · `400` not an array, invalid item (its position is named, e.g. `loads[1]: load_amount must be positive`), out of chronological order, or more than the maximum. Nothing is processed when the list is rejected |

A load has the home task format:
`{"id":"15887","customer_id":"528","load_amount":"$3318.47","time":"2000-01-01T00:00:00Z"}`.
Amounts must be positive with at most two decimals (the `$` is optional); identifiers are at most
50 characters; times are ISO-8601 UTC.

## Business rules and interpretations

- **Limits are inclusive**: a load that brings the day to exactly $5,000 (or the week to exactly
  $20,000) is accepted; going over is declined.
- **Only accepted loads count** toward the limits. A declined load does not use up the day's
  amount or one of its three loads.
- **Rule order** follows the home task: daily amount, weekly amount, daily count. The first rule
  that fails is recorded as the denial reason (`DAILY_AMOUNT`, `WEEKLY_AMOUNT`, `DAILY_COUNT`) and
  the remaining rules are not checked.
- **Days** end at midnight UTC. **Weeks** run from Monday 00:00 UTC to the next Monday, so a week
  can span two months or two years (tested with the week of 2026-12-28).
- **Duplicates**: a load id already seen for the same customer is ignored: no response, but it is
  recorded with status `IGNORED`. The same id for another customer is a different load.
- **Order**: loads are assumed to arrive in chronological order, as in the home task. The list API
  enforces it (equal times are accepted); the file is processed in file order.

## Design

### Flow

```
HTTP ─▶ TracingFilter ─▶ InboundRequestLogFilter ─▶ ApiKeyFilter ─▶ controller
                                                                       │
             FileImportService / LoadListService / ApiController ◀─────┘
                 │  load the limit profiles once per request
                 ▼
             LoadService.process(load, profiles)        one transaction per load
                 │  lock or create the customer, ignore duplicates
                 ▼
             VelocityLimitService                       daily amount → weekly amount → daily count
                 ▼
             fund_load: ACCEPTED / DENIED (+ reason) / IGNORED
```

`LoadService` knows nothing about where a load comes from: the file import, the list API and the
single-load API all validate with the same `LoadRequestParser` and call the same method.

### Data model

All tables are created by Flyway (`src/main/resources/db/migration`), and every table has four
audit columns filled by the database (created/updated time and user, through a trigger).
Hibernate only validates the schema (`ddl-auto=validate`).

| Table | Content |
| --- | --- |
| `customer` | Customers seen in loads, with an optional limit profile |
| `fund_load` | Every load attempt with its outcome: `ACCEPTED`, `DENIED` (with the reason) or `IGNORED` |
| `velocity_limit_profile` | Limits per tier; `DEFAULT` is seeded with the home task values |
| `file_import` | One row per imported file, with its status and counters |
| `inbound_request_log` | One row per API call: request, response, status, duration |

Notable choices:

- **Limits in a table, not in code.** A customer without a profile uses `DEFAULT`; another tier
  (for example higher limits for some customers) is a row, not a release. Profiles are read once
  per request and passed along; there is no cache, so a change applies from the next request.
- **Partial indexes** on `fund_load`: `(customer_id, load_time)` for accepted loads only, which is
  exactly what the limit queries read, and a unique `(customer_id, load_id)` for non-ignored loads,
  so the database also guarantees that a load id is decided only once per customer.
- **Two queries per load at most**: one for the day (count and total together) and one for the
  week (total), the weekly one only when the daily amount passes.
- **No JPA associations**: entities hold ids, so every query is explicit.

### Concurrency

Each load runs in its own transaction and starts by locking the customer row
(`SELECT … FOR UPDATE`). Two loads for the same customer are therefore decided one after the
other, and the limit totals cannot change between the check and the insert. Loads for different
customers run in parallel.

Known limitation: two concurrent first loads for the same **new** customer can both try to create
it; one gets a unique constraint violation and a 500. See the improvements below.

### Why PostgreSQL rather than an in-memory database

The task suggests an in-memory database. I chose PostgreSQL through Testcontainers so the tests run
against the same engine as production: partial indexes, `TIMESTAMPTZ`, row locks and the audit
trigger behave exactly as they will in production, with no dialect differences hiding bugs. The
cost is that Docker must be running for the tests.

### Tracing and request log

- **Tracing** (no library): every request gets a span id (UUID v7), and keeps the caller's
  `trace_id` header or gets a new one. Both are on every log line (MDC) and in the response
  headers. Tables store the span id, so a log line, an `inbound_request_log` row, a `file_import`
  and its `fund_load` rows can be joined; only `inbound_request_log` stores the trace id.
- **`inbound_request_log`**: one row per API call, written once the request completes. Sensitive
  headers (`Authorization`, `Cookie`, `X-Api-Key`, …) are masked, bodies are cut at 64 KB, and a
  failure to write the log never breaks the request. A file upload is stored as a summary of its
  parts (file name, content type, size), never as the file content: reading the raw body would
  leave nothing for the server to parse, and the content is already recorded in `file_import` and
  `fund_load`.

### Security

One shared API key in a servlet filter, without Spring Security: there is no UI and no user
model, so a full security setup would add more than it protects here. The key is compared in
constant time, rejected calls are still traced and logged (key masked), and the application
refuses to start without a key. In production the key comes from an environment variable, never
from a committed file.

## Testing approach

- **Unit tests** (`src/test/java/.../velocityengine`): one test class per class, collaborators
  mocked with Mockito, no Spring context, no database.
- **Integration tests** (`src/test/java/.../integrationtests`) are data-driven: each scenario is a
  folder with the input (file or `request.json`), optional SQL to prepare data, the expected
  response, SQL asserts (`query=` / `result=`) and SQL cleaning, which always runs. Adding a case
  means adding a folder, not Java code.
  - `FileImportIntegrationTest`: `src/test/resources/integration-test/` (limits, boundaries,
    duplicates, custom profile, week across a year, the full home task file)
  - `ApiImportIntegrationTest`: `src/test/resources/integration-test-api/` (single load and list,
    statuses, request log rows, missing API key)
  - `ApiKeyIntegrationTest`: missing, wrong and valid key, key masked in the log
- The integration tests call the application through MockMvc, with the three filters added in the
  production order.

`AGENTS.md` holds the project conventions, and `.claude/skills/velocity-engine-integration-test`
describes how scenarios are written.

## Possible improvements

- **Integration tests on a real server** (`RANDOM_PORT` with `RestClient` or `RestTestClient`):
  MockMvc does not run Tomcat's multipart handling or Spring Boot's filter registration. This would
  also remove a small fallback in the request log that exists only because MockMvc exposes uploads
  differently.
- **New customer race**: create customers with `INSERT … ON CONFLICT DO NOTHING`, then lock, so
  concurrent first loads for a new customer never fail.
- **Cache the limit profiles** (with invalidation on change) instead of reading them per request.
- **Request log in two writes** (on arrival, then on completion), so a request that crashes the
  application still leaves a row; and log the body of calls rejected before the body is read
  (401, 415).
- **API keys per client**, stored hashed, with the client name in the request log; two valid keys
  at once to rotate without downtime; rate limiting per key.
- **One query per load** for the day and week totals (filtered aggregates), if profiling shows the
  second query matters.
- **Large files**: stream the import asynchronously and return an import id to poll, instead of
  holding the request open.
- **Packaging**: a Dockerfile and a Compose file with the database, and OpenTelemetry instead of
  the hand-made tracing once other services join.

## Use of AI

I built this with Claude (Anthropic) as a pair programmer, as allowed by the task.

- **How we worked**: I set the design and the rules (in `AGENTS.md`), and we went step by step,
  one branch per feature. Claude proposed a plan or wrote the code for a step; I reviewed every
  change before it was committed, ran all the tests myself, and asked for changes when something
  did not fit. Commits written with Claude carry a `Co-Authored-By` trailer.
- **Decisions that were mine**, among others:
  - PostgreSQL with Testcontainers, and Flyway for the schema (folder layout, script naming,
    audit columns on every table)
  - limits in a profile table without a cache, reference data with no generated ids, no JPA
    associations
  - the tracing design, and the `inbound_request_log` table recording every API call
  - an API key on every call, with 401 and no message for a bad key
  - the rule order and inclusive limits, a single write for the request log, chronological order
    required for lists
  - the data-driven integration tests run locally against a real database, with their conventions
    written as a Claude skill (`.claude/skills/velocity-engine-integration-test`) so new scenarios
    follow the same rules
- **Where AI helped most**: writing code and tests quickly, scenario files, and checking edge
  cases (week boundaries, the order of rules, multipart pitfalls).
- **What I checked closely**: business rules against the expected output, transaction and lock
  boundaries, and anything security-related.
