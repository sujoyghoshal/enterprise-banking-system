#!/bin/bash
# Run MySQL 8.4 locally WITHOUT Docker (macOS, Apple Silicon or Intel), using the official tarball.
#   ./infrastructure/scripts/local-mysql.sh init    # first time: create data dir, root password, schemas, users
#   ./infrastructure/scripts/local-mysql.sh start | stop | status
# Settings come from the repository .env (see .env.example).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
# Read KEY=VALUE lines without executing them (values may contain spaces or symbols)
if [ -f "$ROOT/.env" ]; then
  while IFS= read -r line || [ -n "$line" ]; do
    case "$line" in ''|\#*) continue ;; esac
    key="${line%%=*}"; val="${line#*=}"
    [[ "$key" =~ ^[A-Z_][A-Z0-9_]*$ ]] && export "$key=$val"
  done < "$ROOT/.env"
fi
MYSQL_HOME="${MYSQL_HOME:-$HOME/.local/share/ebank/mysql-8.4.11-macos15-arm64}"
DATA_DIR="${MYSQL_DATA_DIR:-$HOME/.local/share/ebank/mysql-data}"
PORT="${MYSQL_PORT:-3306}"
SOCK="$DATA_DIR/mysql.sock"
CLIENT=("$MYSQL_HOME/bin/mysql" --protocol=TCP -h127.0.0.1 -P"$PORT" -uroot)

running() { "$MYSQL_HOME/bin/mysqladmin" --protocol=TCP -h127.0.0.1 -P"$PORT" -uroot -p"${MYSQL_ROOT_PASSWORD:-}" ping >/dev/null 2>&1; }

start() {
  if running; then echo "MySQL already running on port $PORT"; return; fi
  "$MYSQL_HOME/bin/mysqld" --datadir="$DATA_DIR" --port="$PORT" --bind-address=127.0.0.1 --socket="$SOCK" \
      --mysqlx=OFF --log-error="$DATA_DIR/mysqld.err" --pid-file="$DATA_DIR/mysqld.pid" --daemonize >/dev/null
  for _ in $(seq 1 60); do running && { echo "MySQL started on 127.0.0.1:$PORT"; return; }; sleep 1; done
  echo "MySQL did not start, see $DATA_DIR/mysqld.err" >&2; exit 1
}

case "${1:-}" in
  init)
    : "${MYSQL_ROOT_PASSWORD:?set MYSQL_ROOT_PASSWORD in .env}"
    if [ ! -d "$DATA_DIR/mysql" ]; then
      mkdir -p "$DATA_DIR"
      "$MYSQL_HOME/bin/mysqld" --initialize-insecure --datadir="$DATA_DIR" --log-error="$DATA_DIR/init.err"
      "$MYSQL_HOME/bin/mysqld" --datadir="$DATA_DIR" --port="$PORT" --bind-address=127.0.0.1 --socket="$SOCK" \
          --mysqlx=OFF --log-error="$DATA_DIR/mysqld.err" --pid-file="$DATA_DIR/mysqld.pid" --daemonize >/dev/null
      for _ in $(seq 1 60); do "${CLIENT[@]}" -e "select 1" >/dev/null 2>&1 && break; sleep 1; done
      "${CLIENT[@]}" -e "ALTER USER 'root'@'localhost' IDENTIFIED BY '${MYSQL_ROOT_PASSWORD}';"
    else
      start
    fi
    "${CLIENT[@]}" -p"$MYSQL_ROOT_PASSWORD" <<SQL
CREATE DATABASE IF NOT EXISTS auth_db    CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS account_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS '${AUTH_DB_USERNAME:-auth_user}'@'localhost'       IDENTIFIED BY '${AUTH_DB_PASSWORD}';
CREATE USER IF NOT EXISTS '${ACCOUNT_DB_USERNAME:-account_user}'@'localhost' IDENTIFIED BY '${ACCOUNT_DB_PASSWORD}';
GRANT ALL PRIVILEGES ON auth_db.*    TO '${AUTH_DB_USERNAME:-auth_user}'@'localhost';
GRANT ALL PRIVILEGES ON account_db.* TO '${ACCOUNT_DB_USERNAME:-account_user}'@'localhost';
FLUSH PRIVILEGES;
SQL
    echo "Schemas auth_db, account_db and their users are ready." ;;
  start) start ;;
  stop)
    if running; then "$MYSQL_HOME/bin/mysqladmin" --protocol=TCP -h127.0.0.1 -P"$PORT" -uroot -p"$MYSQL_ROOT_PASSWORD" shutdown && echo "MySQL stopped"; else echo "MySQL not running"; fi ;;
  status) running && echo "running on 127.0.0.1:$PORT" || echo "stopped" ;;
  *) echo "usage: $0 init|start|stop|status"; exit 1 ;;
esac
