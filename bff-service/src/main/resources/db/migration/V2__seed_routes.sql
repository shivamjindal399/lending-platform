INSERT INTO downstream_services (name, base_url, default_timeout_ms) VALUES
  ('auth-service',     '${auth_url}',     3000),
  ('customer-service', '${customer_url}', 3000),
  ('kyc-service',      '${kyc_url}',      3000);

INSERT INTO api_routes (id, http_method, public_path, service_name, downstream_method, downstream_path, timeout_ms, enabled, description, created_at, updated_at) VALUES
  (1,  'POST',  '/v1/auth/otp/send',              'auth-service',     'POST',  '/internal/auth/initiate?authType=MOBILE_OTP', 5000, TRUE, 'Send a login OTP', NOW(6), NOW(6)),
  (2,  'POST',  '/v1/auth/otp/verify',            'auth-service',     'POST',  '/internal/auth/verify?authType=MOBILE_OTP',   NULL, TRUE, 'Verify OTP, get tokens', NOW(6), NOW(6)),
  (3,  'POST',  '/v1/auth/token/refresh',         'auth-service',     'POST',  '/internal/auth/refresh',                      NULL, TRUE, 'Rotate refresh token', NOW(6), NOW(6)),
  (4,  'POST',  '/v1/auth/logout',                'auth-service',     'POST',  '/internal/auth/logout',                       NULL, TRUE, 'End this session', NOW(6), NOW(6)),
  (5,  'POST',  '/v1/customers/register',         'customer-service', 'POST',  '/internal/customers',                         NULL, TRUE, 'Register the logged-in user as a customer', NOW(6), NOW(6)),
  (6,  'GET',   '/v1/customers/me',               'customer-service', 'GET',   '/internal/customers/{customerId}',            NULL, TRUE, 'My profile', NOW(6), NOW(6)),
  (7,  'PATCH', '/v1/customers/me',               'customer-service', 'PATCH', '/internal/customers/{customerId}',            NULL, TRUE, 'Update my profile', NOW(6), NOW(6)),
  (8,  'GET',   '/v1/customers/me/status-history','customer-service', 'GET',   '/internal/customers/{customerId}/status-history', NULL, TRUE, 'My lifecycle history', NOW(6), NOW(6)),
  (9,  'POST',  '/v1/kyc/{type}/initiate',        'kyc-service',      'POST',  '/internal/kyc/{type}/initiate',               NULL, TRUE, 'Start KYC (ckyc)', NOW(6), NOW(6)),
  (10, 'GET',   '/v1/kyc/status',                 'kyc-service',      'GET',   '/internal/kyc/customers/{customerId}/latest', NULL, TRUE, 'My latest KYC result', NOW(6), NOW(6));

INSERT INTO route_rules (route_id, rule_order, rule_type, params, enabled) VALUES
  -- OTP send: max 3 per mobile per 10 minutes, and 20 per client IP per 10 minutes
  (1, 1, 'RATE_LIMIT', '{"keySource": "body.mobile", "limit": 3, "windowSeconds": 600}', TRUE),
  (1, 2, 'RATE_LIMIT', '{"keySource": "ip", "limit": 20, "windowSeconds": 600}', TRUE),
  (2, 1, 'RATE_LIMIT', '{"keySource": "ip", "limit": 30, "windowSeconds": 600}', TRUE),
  (4, 1, 'AUTH_REQUIRED', '{"endsSession": true}', TRUE),
  (5, 1, 'AUTH_REQUIRED', '{}', TRUE),
  (5, 2, 'RESOLVE_CUSTOMER', '{"required": false}', TRUE),
  (6, 1, 'AUTH_REQUIRED', '{}', TRUE),
  (6, 2, 'RESOLVE_CUSTOMER', '{"required": true}', TRUE),
  (7, 1, 'AUTH_REQUIRED', '{}', TRUE),
  (7, 2, 'RESOLVE_CUSTOMER', '{"required": true}', TRUE),
  (8, 1, 'AUTH_REQUIRED', '{}', TRUE),
  (8, 2, 'RESOLVE_CUSTOMER', '{"required": true}', TRUE),
  -- KYC is only for registered customers who are not already verified / in progress
  (9, 1, 'AUTH_REQUIRED', '{}', TRUE),
  (9, 2, 'RESOLVE_CUSTOMER', '{"required": true}', TRUE),
  (9, 3, 'CUSTOMER_STATUS', '{"allowed": ["REGISTERED", "KYC_REJECTED"]}', TRUE),
  (10, 1, 'AUTH_REQUIRED', '{}', TRUE),
  (10, 2, 'RESOLVE_CUSTOMER', '{"required": true}', TRUE);
