-- Per-IP limits are only a coarse abuse guard: many real users share one IP (mobile carrier NAT,
-- offices), and the strict per-mobile limit (3 OTPs / 10 min) stays. Raised from 20 / 30.
UPDATE route_rules SET params = '{"keySource": "ip", "limit": 100, "windowSeconds": 600}'
 WHERE route_id = 1 AND rule_type = 'RATE_LIMIT' AND JSON_UNQUOTE(JSON_EXTRACT(params, '$.keySource')) = 'ip';
UPDATE route_rules SET params = '{"keySource": "ip", "limit": 200, "windowSeconds": 600}'
 WHERE route_id = 2 AND rule_type = 'RATE_LIMIT' AND JSON_UNQUOTE(JSON_EXTRACT(params, '$.keySource')) = 'ip';
