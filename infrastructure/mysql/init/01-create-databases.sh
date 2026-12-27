#!/bin/bash
# Runs once inside the official mysql:8.4 image on first start (docker-entrypoint-initdb.d).
# One schema + one least-privilege user per service: services never share tables.
set -euo pipefail
: "${AUTH_DB_PASSWORD:?AUTH_DB_PASSWORD is required}"
: "${ACCOUNT_DB_PASSWORD:?ACCOUNT_DB_PASSWORD is required}"
mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" <<SQL
CREATE DATABASE IF NOT EXISTS auth_db    CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS account_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS '${AUTH_DB_USERNAME:-auth_user}'@'%'       IDENTIFIED BY '${AUTH_DB_PASSWORD}';
CREATE USER IF NOT EXISTS '${ACCOUNT_DB_USERNAME:-account_user}'@'%' IDENTIFIED BY '${ACCOUNT_DB_PASSWORD}';
GRANT ALL PRIVILEGES ON auth_db.*    TO '${AUTH_DB_USERNAME:-auth_user}'@'%';
GRANT ALL PRIVILEGES ON account_db.* TO '${ACCOUNT_DB_USERNAME:-account_user}'@'%';
FLUSH PRIVILEGES;
SQL
