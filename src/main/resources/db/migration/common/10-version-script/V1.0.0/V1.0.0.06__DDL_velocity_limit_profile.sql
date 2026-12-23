-- =============================================================================
-- V1.0.0.06 - Velocity limit profile
-- Limits are data, grouped in profiles (tiers): most customers share the DEFAULT
-- profile; a specific customer can get a dedicated profile when needed.
-- Also links customer to its profile (NULL = DEFAULT profile).
-- Depends on customer (V1.0.0.03) and set_update_audit() (V1.0.0.01).
-- =============================================================================

CREATE TABLE velocity_limit_profile
(
    id                   BIGINT GENERATED ALWAYS AS IDENTITY,
    profile_code         VARCHAR(50)    NOT NULL,
    description          VARCHAR(255),
    daily_amount_limit   NUMERIC(19, 2) NOT NULL,
    weekly_amount_limit  NUMERIC(19, 2) NOT NULL,
    daily_count_limit    INTEGER        NOT NULL,

    -- audit columns (database-managed, not mapped in Java)
    created_datetime     TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_datetime     TIMESTAMPTZ    NOT NULL DEFAULT now(),
    created_user         VARCHAR(100)   NOT NULL DEFAULT current_user,
    updated_user         VARCHAR(100)   NOT NULL DEFAULT current_user,

    CONSTRAINT pk_velocity_limit_profile PRIMARY KEY (id),
    CONSTRAINT uk_velocity_limit_profile_profile_code UNIQUE (profile_code),
    CONSTRAINT ck_velocity_limit_profile_daily_amount CHECK (daily_amount_limit > 0),
    CONSTRAINT ck_velocity_limit_profile_weekly_amount CHECK (weekly_amount_limit > 0),
    CONSTRAINT ck_velocity_limit_profile_daily_count CHECK (daily_count_limit > 0)
);

COMMENT ON TABLE velocity_limit_profile IS 'Velocity limits grouped in profiles; customers without a profile use DEFAULT.';
COMMENT ON COLUMN velocity_limit_profile.profile_code IS 'Unique business code of the profile, e.g. DEFAULT, PREMIUM.';
COMMENT ON COLUMN velocity_limit_profile.daily_amount_limit IS 'Maximum total amount of accepted loads per UTC day (inclusive).';
COMMENT ON COLUMN velocity_limit_profile.weekly_amount_limit IS 'Maximum total amount of accepted loads per week, Monday to Sunday UTC (inclusive).';
COMMENT ON COLUMN velocity_limit_profile.daily_count_limit IS 'Maximum number of accepted loads per UTC day.';

CREATE TRIGGER trg_velocity_limit_profile_audit
    BEFORE UPDATE
    ON velocity_limit_profile
    FOR EACH ROW
EXECUTE FUNCTION set_update_audit();

-- -----------------------------------------------------------------------------
-- customer -> velocity_limit_profile
-- -----------------------------------------------------------------------------
ALTER TABLE customer
    ADD COLUMN velocity_limit_profile_id BIGINT;

ALTER TABLE customer
    ADD CONSTRAINT fk_customer_velocity_limit_profile
        FOREIGN KEY (velocity_limit_profile_id) REFERENCES velocity_limit_profile (id);

COMMENT ON COLUMN customer.velocity_limit_profile_id IS 'Velocity limit profile of the customer; NULL means the DEFAULT profile.';
