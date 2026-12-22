-- =============================================================================
-- V1.0.0.04 - File import
-- One row per file submitted through the file import API.
-- Depends on set_update_audit() from V1.0.0.01.
-- =============================================================================

CREATE TABLE file_import
(
    id                BIGINT GENERATED ALWAYS AS IDENTITY,
    span_id           VARCHAR(36)   NOT NULL,
    file_name         VARCHAR(255)  NOT NULL,
    file_status       VARCHAR(20)   NOT NULL,
    started_at        TIMESTAMPTZ   NOT NULL,
    ended_at          TIMESTAMPTZ,
    total_lines       INTEGER       NOT NULL DEFAULT 0,
    accepted_count    INTEGER       NOT NULL DEFAULT 0,
    denied_count      INTEGER       NOT NULL DEFAULT 0,
    ignored_count     INTEGER       NOT NULL DEFAULT 0,
    error_count       INTEGER       NOT NULL DEFAULT 0,
    error_message     TEXT,

    -- audit columns (database-managed, not mapped in Java)
    created_datetime  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_datetime  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_user      VARCHAR(100)  NOT NULL DEFAULT current_user,
    updated_user      VARCHAR(100)  NOT NULL DEFAULT current_user,

    CONSTRAINT pk_file_import PRIMARY KEY (id),
    CONSTRAINT ck_file_import_file_status CHECK (file_status IN ('RUNNING', 'COMPLETED', 'FAILED')),
    CONSTRAINT ck_file_import_ended_after_start CHECK (ended_at IS NULL OR ended_at >= started_at),
    CONSTRAINT ck_file_import_counts CHECK (
        total_lines >= 0 AND accepted_count >= 0 AND denied_count >= 0
        AND ignored_count >= 0 AND error_count >= 0)
);

COMMENT ON TABLE file_import IS 'Files submitted through the file import API, with processing status and counters.';
COMMENT ON COLUMN file_import.span_id IS 'Span id of the HTTP request that submitted the file (links to inbound_request_log.span_id).';
COMMENT ON COLUMN file_import.error_count IS 'Lines that could not be processed (malformed JSON, invalid amount, ...).';
COMMENT ON COLUMN file_import.error_message IS 'Reason the whole import failed, when file_status = FAILED.';

CREATE INDEX ix_file_import_span_id ON file_import (span_id);

CREATE TRIGGER trg_file_import_audit
    BEFORE UPDATE
    ON file_import
    FOR EACH ROW
EXECUTE FUNCTION set_update_audit();
