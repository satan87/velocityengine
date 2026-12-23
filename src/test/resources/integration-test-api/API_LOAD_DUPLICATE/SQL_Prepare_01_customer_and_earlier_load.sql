INSERT INTO customer (customer_id) VALUES ('952');
INSERT INTO fund_load (span_id, load_id, customer_id, load_amount, load_time, status)
SELECT 'prepare', '2201', id, 100.00, '2000-01-03T08:00:00Z', 'ACCEPTED' FROM customer WHERE customer_id = '952';
