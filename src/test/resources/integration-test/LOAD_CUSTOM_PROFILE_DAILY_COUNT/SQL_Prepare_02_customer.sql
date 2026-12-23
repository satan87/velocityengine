INSERT INTO customer (customer_id, velocity_limit_profile_id)
SELECT '920', id FROM velocity_limit_profile WHERE profile_code = 'TEST_DAILY_COUNT_2';
