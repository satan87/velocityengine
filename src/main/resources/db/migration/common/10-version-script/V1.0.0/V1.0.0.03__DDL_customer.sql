-- =============================================================================
-- V1.0.0.03 - Customer
-- One row per customer seen in a load attempt.
-- customer_id is the external identifier received in the payload.
-- Depends on set_update_audit() from V1.0.0.01.
-- =============================================================================

CREATE TABLE customer
(
    id                BIGINT GENERATED ALWAYS AS IDENTITY,
    customer_id       VARCHAR(50)   NOT NULL,

    -- audit columns (database-managed, not mapped in Java)
    created_datetime  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_datetime  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    created_user      VARCHAR(100)  NOT NULL DEFAULT current_user,
    updated_user      VARCHAR(100)  NOT NULL DEFAULT current_user,

    CONSTRAINT pk_customer PRIMARY KEY (id),
    CONSTRAINT uk_customer_customer_id UNIQUE (customer_id)
);

COMMENT ON TABLE customer IS 'Customers seen in load attempts.';
COMMENT ON COLUMN customer.customer_id IS 'External customer identifier, as received in the load payload.';

CREATE TRIGGER trg_customer_audit
    BEFORE UPDATE
    ON customer
    FOR EACH ROW
EXECUTE FUNCTION set_update_audit();
