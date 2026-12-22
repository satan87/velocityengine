-- =============================================================================
-- V1.0.0.05 - Fund load
-- Every load attempt received, whatever the outcome (accepted, denied, ignored).
-- Named fund_load because LOAD is a PostgreSQL keyword.
-- Depends on customer (V1.0.0.03) and set_update_audit() (V1.0.0.01).
-- =============================================================================

CREATE TABLE fund_load
(
    id                BIGINT GENERATED ALWAYS AS IDENTITY,
    span_id           VARCHAR(36)    NOT NULL,
    load_id           VARCHAR(50)    NOT NULL,
    customer_id       BIGINT         NOT NULL,
    load_amount       NUMERIC(19, 2) NOT NULL,
    load_time         TIMESTAMPTZ    NOT NULL,
    status            VARCHAR(10)    NOT NULL,
    denial_reason     VARCHAR(30),

    -- audit columns (database-managed, not mapped in Java)
    created_datetime  TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_datetime  TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_user      VARCHAR(100)   NOT NULL DEFAULT current_user,
    updated_user      VARCHAR(100)   NOT NULL DEFAULT current_user,

    CONSTRAINT pk_fund_load PRIMARY KEY (id),
    CONSTRAINT fk_fund_load_customer FOREIGN KEY (customer_id) REFERENCES customer (id),
    CONSTRAINT ck_fund_load_status CHECK (status IN ('ACCEPTED', 'DENIED', 'IGNORED')),
    CONSTRAINT ck_fund_load_amount CHECK (load_amount >= 0),
    CONSTRAINT ck_fund_load_denial_reason CHECK (
        (status = 'DENIED' AND denial_reason IS NOT NULL)
        OR (status <> 'DENIED' AND denial_reason IS NULL))
);

COMMENT ON TABLE fund_load IS 'All load attempts received, with their outcome.';
COMMENT ON COLUMN fund_load.load_id IS 'Load identifier from the payload; unique per customer among non-ignored loads.';
COMMENT ON COLUMN fund_load.customer_id IS 'Internal customer id (FK to customer.id).';
COMMENT ON COLUMN fund_load.status IS 'ACCEPTED, DENIED (a velocity limit was hit) or IGNORED (duplicate load id for this customer).';
COMMENT ON COLUMN fund_load.denial_reason IS 'Limit that caused the denial (e.g. DAILY_AMOUNT, WEEKLY_AMOUNT, DAILY_COUNT); only set when DENIED.';
COMMENT ON COLUMN fund_load.span_id IS 'Span id of the HTTP request that carried this load (links to inbound_request_log.span_id).';

-- A load id counts once per customer: duplicates are stored as IGNORED and are
-- excluded, so the database itself guarantees a load is never decided twice.
CREATE UNIQUE INDEX uk_fund_load_customer_load_id
    ON fund_load (customer_id, load_id)
    WHERE status <> 'IGNORED';

-- Velocity checks only sum accepted loads for a customer over a time window.
CREATE INDEX ix_fund_load_customer_time_accepted
    ON fund_load (customer_id, load_time)
    WHERE status = 'ACCEPTED';

CREATE INDEX ix_fund_load_span_id ON fund_load (span_id);

CREATE TRIGGER trg_fund_load_audit
    BEFORE UPDATE
    ON fund_load
    FOR EACH ROW
EXECUTE FUNCTION set_update_audit();
