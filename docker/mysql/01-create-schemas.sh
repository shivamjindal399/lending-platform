#!/bin/bash
# Runs once, when the MySQL data volume is first created.
# Database per service: each service gets its own schema and its own user that can
# only touch that schema, so "no service reads another's tables" is enforced by MySQL.
set -euo pipefail

mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" <<SQL
CREATE DATABASE IF NOT EXISTS auth_db     CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS customer_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS kyc_db      CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS bff_db      CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'auth_svc'@'%'     IDENTIFIED BY '${AUTH_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'customer_svc'@'%' IDENTIFIED BY '${CUSTOMER_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'kyc_svc'@'%'      IDENTIFIED BY '${KYC_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'bff_svc'@'%'      IDENTIFIED BY '${BFF_DB_PASSWORD}';

GRANT ALL PRIVILEGES ON auth_db.*     TO 'auth_svc'@'%';
GRANT ALL PRIVILEGES ON customer_db.* TO 'customer_svc'@'%';
GRANT ALL PRIVILEGES ON kyc_db.*      TO 'kyc_svc'@'%';
GRANT ALL PRIVILEGES ON bff_db.*      TO 'bff_svc'@'%';
FLUSH PRIVILEGES;
SQL
echo "Created schemas auth_db, customer_db, kyc_db, bff_db with one user each"
