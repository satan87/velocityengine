---
name: velocity-engine-integration-test
description: Create or update a data-driven integration test scenario for the Velocity Engine file import or single-load API (folder of input file or request, SQL prepare/assert/cleaning files, method source entry).
---

# Velocity Engine: create or update an integration test scenario

Use this when asked to add, change or remove a file import integration test in the
`velocityengine` project. Scenarios are data-driven: one folder per scenario, run by
`FileImportIntegrationTest`.

Work one step at a time and let the user review: do not create several scenarios, or
change the runner, unless asked.

## Where things live

- Runner: `src/test/java/ca/savoini/nicolas/integrationtests/FileImportIntegrationTest.java`
  (extends `AbstractIntegrationTest`: full Spring context, `integration-test` profile,
  PostgreSQL via Testcontainers).
- Scenarios: `src/test/resources/integration-test/<SCENARIO_FOLDER>/`
  - root folder name is lowercase: `integration-test`;
  - scenario folder names are UPPER_SNAKE_CASE, describing the case, e.g. `LOAD_EMPTY_FILE`,
    `LOAD_DUPLICATE_ID_SAME_CUSTOMER`, `LOAD_DAILY_AMOUNT_EXCEEDED`.
- Project rules: read `AGENTS.md` at the project root first and follow it.

## Files in a scenario folder

| File | When it runs | Content |
| --- | --- | --- |
| `SQL_Prepare_NN_<description>.sql` | before the HTTP call | SQL that sets up data (optional) |
| input file, e.g. `input_<description>.txt` | uploaded to `POST /api/file/file-import` | one JSON load attempt per line |
| `expected_output.txt` (optional) | after the HTTP call | expected response body, one JSON line per processed load, compared line by line |
| `SQL_Assert_NN_<description>.properties` | after the HTTP call | `query=` returning exactly one value, `result=` the expected value |
| `SQL_Cleaning_NN_<description>.sql` | always, at the end (even if an assert fails) | SQL that puts the database back as it was |

- `NN` is a two-digit order (`01`, `02`, ...). Files of the same kind run in file name order.
- `<description>` is short snake_case naming what the file does (`file_import`, `customer`, `fund_load`).

### Expected output

- One line per load that gets a response, in input order, exactly as the API writes it:
  `{"id":"15887","customer_id":"528","accepted":true}` (property order: `id`, `customer_id`, `accepted`).
- Ignored duplicates and invalid lines produce no line.
- An empty file means "the response body is empty". No file means "the body is not checked".
- Trailing empty lines are ignored.

### Assert file format

```properties
# What this checks, in one line
query=SELECT COUNT(*) FROM fund_load WHERE status = 'ACCEPTED'
result=3
```

- The query returns a single row with a single column; the comparison is on the string value.
- When a check covers several columns of one row, return them joined instead of a `COUNT(*)`, so a
  failure shows which column differs:
  `SELECT CONCAT_WS(' | ', response_status, COALESCE(request_body, '<null>')) FROM ... WHERE ...`
  with `result=200 | {...}`. Show NULLs with `COALESCE(column, '<null>')` and trim trailing newlines
  (`TRIM(BOTH E'\n' FROM column)`) so the result fits on one line.
- One check per file. Prefer a single scalar; filter on values specific to the
  scenario (e.g. `file_name = 'input_<description>.txt'`) so scenarios cannot interfere.
- Booleans compare as Postgres strings (`t` / `f`); amounts as `NUMERIC(19,2)` strings (`3318.47`).
- The runner logs every assert on one line: file, query, result and expected result.

### Request log

- The runner sends the scenario folder name as the `trace_id` header, so folder names are
  **36 characters at most**, and the file import's `inbound_request_log` row is found with
  `trace_id = '<SCENARIO_FOLDER>'`. Its `request_body` is a summary of the multipart parts
  (`name`, `fileName`, `contentType`, `sizeBytes`), never the file content.
- Every file scenario cleans that row: `SQL_Cleaning_NN_inbound_request_log.sql` with
  `DELETE FROM inbound_request_log WHERE trace_id = '<SCENARIO_FOLDER>';`.

### Cleaning rules

- Cleaning must remove everything the scenario created: rows from prepare scripts and rows
  created by the import itself.
- Delete children before parents (foreign keys): `fund_load` before `customer`, `customer` before a
  test `velocity_limit_profile`; `file_import` and `inbound_request_log` independently.
- Never delete or change the `DEFAULT` velocity limit profile (seeded by Flyway); create a
  dedicated test profile in a `SQL_Prepare_*` script instead.
- Scope deletes to the scenario (file name, customer ids used in the input) rather than truncating tables.

## Steps: create a scenario

1. Agree with the user on the case to test and the expected outcome (HTTP status, rows created).
2. Create the folder `src/test/resources/integration-test/<SCENARIO_FOLDER>/`.
3. Add the input file. Use the payload format from the brief, one JSON object per line:
   `{"id":"15887","customer_id":"528","load_amount":"$3318.47","time":"2000-01-01T00:00:00Z"}`.
   An empty scenario uses an empty file.
4. Add `SQL_Prepare_*` files only if the scenario needs existing data.
5. Add `expected_output.txt` with the expected response lines (empty file if no line is expected).
6. Add one `SQL_Assert_*` file per check, numbered in reading order.
7. Add `SQL_Cleaning_*` files covering everything created.
8. Register the scenario in the `scenarios()` method source of `FileImportIntegrationTest`:
   `Arguments.of("<SCENARIO_FOLDER>", "<input file name>", <expected HTTP status>)`.
9. Tell the user how to run it (run `FileImportIntegrationTest`; each scenario appears under its
   folder name) and list the files created.

## API scenarios (single load and load list)

Same principles, different runner and root folder:

- Runner: `ApiImportIntegrationTest` (`POST /api/load` and `POST /api/loads`); shared scenario code is in `AbstractIntegrationTest`,
  whose `mockMvc` sends the valid API key on every request (file and API scenarios alike). API key checks
  themselves live in `ApiKeyIntegrationTest`; a scenario can also send no key by adding an empty
  `no_api_key` marker file to its folder (expected status 401, empty `expected_output.txt`).
- Scenarios: `src/test/resources/integration-test-api/<API_SCENARIO_FOLDER>/`, folder names start with `API_`
  and are **36 characters at most**: the runner sends the folder name as the `trace_id` header.
- `request.json`: the request body, sent as `application/json`: one load attempt (same format as a file line)
  for `/api/load`, a JSON array of them for `/api/loads`.
- `expected_output.txt` (optional): the expected response body. Empty file for `204 No Content`.
  No file for error responses (problem details): check them with an assert on `inbound_request_log.response_body`.
- Find the scenario's log row with `WHERE trace_id = '<API_SCENARIO_FOLDER>'`; cleaning deletes it the same way.
- Register it in `scenarios()` of `ApiImportIntegrationTest`: `Arguments.of("<API_SCENARIO_FOLDER>", LOAD_URL or LOAD_LIST_URL, <expected HTTP status>)`.
- Expected statuses: 200 accepted or denied, 204 ignored duplicate (single load only), 400 invalid or
  malformed request. The load list is answered as one JSON array on one line (duplicates get no
  entry); a list out of chronological order, too long, or with an invalid item is rejected with 400
  before any load is processed.

## Steps: update a scenario

1. Read every file in the scenario folder and its `scenarios()` entry first.
2. Change only what was asked. Keep existing numbering; insert new files with the next free number,
   or renumber only if the user asks.
3. If the input file changes, review `expected_output.txt`, the asserts and the cleaning scripts so they still match.
4. If the folder or input file is renamed, update the `scenarios()` entry and any `file_name` filters.

## Steps: remove a scenario

Remove the `scenarios()` entry and the scenario folder. Ask before deleting files.

## Do not

- Do not change `FileImportIntegrationTest` (runner logic, assert format) unless asked.
- Do not put Java assertions in scenarios: checks belong in `SQL_Assert_*` files.
- Do not leave data behind: a scenario that passes must leave the database as it found it.
