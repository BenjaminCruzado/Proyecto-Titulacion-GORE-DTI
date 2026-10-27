#!/usr/bin/env bash
set -Eeuo pipefail
: "${GORE_DTI_APP_PASSWORD:?GORE_DTI_APP_PASSWORD is required}"
DB_USER="${DB_USER:-gore_dti_app}"
DB_NAME="${DB_NAME:-gore_dti}"

psql --set=ON_ERROR_STOP=1 \
  --username "$POSTGRES_USER" \
  --dbname "$POSTGRES_DB" \
  --set=app_user="$DB_USER" \
  --set=app_database="$DB_NAME" \
  --set=app_password="$GORE_DTI_APP_PASSWORD" <<'SQL'
CREATE ROLE :"app_user"
  WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION
  PASSWORD :'app_password';
CREATE DATABASE :"app_database" OWNER :"app_user";
SQL
