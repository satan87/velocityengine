-- =============================================================================
-- V1.0.0.01 - Shared audit trigger function
-- Must run before any table that attaches it (see V1.0.0.02 onwards).
-- =============================================================================

-- -----------------------------------------------------------------------------
-- Shared audit trigger function: keeps updated_datetime / updated_user current.
-- Column DEFAULTs only apply on INSERT, so UPDATEs need this trigger.
-- Every table with the audit columns attaches it with a BEFORE UPDATE trigger.
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION set_update_audit()
    RETURNS trigger
    LANGUAGE plpgsql
AS
$$
BEGIN
    NEW.updated_datetime := now();
    NEW.updated_user := current_user;
    RETURN NEW;
END;
$$;
