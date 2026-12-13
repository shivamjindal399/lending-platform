-- KYC types as data. Only CKYC is implemented; the others show how a type is switched on later
-- (insert/enable a row + deploy its KycFlow class), with no schema change.
INSERT INTO kyc_type_config (kyc_type, provider, enabled, config, updated_at) VALUES
  ('CKYC',       'CERSAI',     TRUE,  '{"nameMatchThreshold": 0.85, "maxAttempts": 3, "initialBackoffMs": 500}', NOW(6)),
  ('OKYC',       'UIDAI',      FALSE, '{"nameMatchThreshold": 0.85, "maxAttempts": 3, "initialBackoffMs": 500}', NOW(6)),
  ('VKYC',       'VKYC_VENDOR',FALSE, '{"faceMatchThreshold": 0.80, "maxAttempts": 1, "initialBackoffMs": 0}',   NOW(6)),
  ('DIGILOCKER', 'DIGILOCKER', FALSE, '{"nameMatchThreshold": 0.85, "maxAttempts": 3, "initialBackoffMs": 500}', NOW(6));
