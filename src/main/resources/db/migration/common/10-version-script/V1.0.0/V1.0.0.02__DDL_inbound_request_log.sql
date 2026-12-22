-- =============================================================================
-- V1.0.0.02 - Inbound HTTP request log
-- One row per inbound HTTP request, written by the request-logging filter.
-- trace_id is shared across applications; span_id is specific to this application
-- and this request. Both are set by the tracing filter (UUID v7).
-- Depends on set_update_audit() from V1.0.0.01.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- inbound_request_log
-- -----------------------------------------------------------------------------
CREATE TABLE inbound_request_log
(
    id                BIGINT GENERATED ALWAYS AS IDENTITY,
    trace_id          VARCHAR(36)   NOT NULL,
    span_id           VARCHAR(36)   NOT NULL,
    http_method       VARCHAR(10)   NOT NULL,
    url_path          VARCHAR(2048) NOT NULL,
    query_string      VARCHAR(4096),
    content_type      VARCHAR(255),
    client_ip         VARCHAR(45),
    request_headers   TEXT,
    request_body      TEXT,
    response_status   SMALLINT,
    response_body     TEXT,
    received_at       TIMESTAMPTZ   NOT NULL,
    completed_at      TIMESTAMPTZ,
    duration_ms       BIGINT,

    -- audit columns (database-managed, not mapped in Java)
    created_datetime  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_datetime  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_user      VARCHAR(100)  NOT NULL DEFAULT current_user,
    updated_user      VARCHAR(100)  NOT NULL DEFAULT current_user,

    CONSTRAINT pk_inbound_request_log PRIMARY KEY (id),
    CONSTRAINT ck_inbound_request_log_duration CHECK (duration_ms IS NULL OR duration_ms >= 0)
);

COMMENT ON TABLE inbound_request_log IS 'One row per inbound HTTP request (all API endpoints).';
COMMENT ON COLUMN inbound_request_log.trace_id IS 'Trace id shared across applications: taken from the incoming trace_id header, or generated (UUID v7) when absent. Must be propagated on outgoing calls. Also present in application logs.';
COMMENT ON COLUMN inbound_request_log.span_id IS 'Span id specific to this application and this request (UUID v7). Other tables reference the request through this value. Also present in application logs.';
COMMENT ON COLUMN inbound_request_log.request_headers IS 'Request headers as plain text; sensitive values (Authorization, Cookie) must be masked before insert.';
COMMENT ON COLUMN inbound_request_log.request_body IS 'Raw request body; may be truncated for large file uploads.';

CREATE INDEX ix_inbound_request_log_trace_id ON inbound_request_log (trace_id);
CREATE INDEX ix_inbound_request_log_span_id ON inbound_request_log (span_id);

CREATE TRIGGER trg_inbound_request_log_audit
    BEFORE UPDATE
    ON inbound_request_log
    FOR EACH ROW
EXECUTE FUNCTION set_update_audit();
