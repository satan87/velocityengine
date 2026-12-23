-- =============================================================================
-- V1.0.0.07 - DEFAULT velocity limit profile
-- Limits from the home task: $5,000 per day, $20,000 per week, 3 loads per day.
-- Depends on velocity_limit_profile (V1.0.0.06).
-- =============================================================================

INSERT INTO velocity_limit_profile (profile_code, description, daily_amount_limit, weekly_amount_limit, daily_count_limit)
VALUES ('DEFAULT', 'Standard limits applied to every customer without a dedicated profile', 5000.00, 20000.00, 3);
