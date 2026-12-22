DELETE FROM fund_load WHERE customer_id IN (SELECT id FROM customer WHERE customer_id IN ('900', '901'));
