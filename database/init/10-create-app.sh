#!/usr/bin/env bash
set -Eeuo pipefail
: "${GORE_DTI_APP_PASSWORD:?GORE_DTI_APP_PASSWORD is required}"
psql --set=ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" --set=app_password="$GORE_DTI_APP_PASSWORD" <<'SQL'
CREATE ROLE gore_dti_app
  WITH LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION
  PASSWORD :'app_password';
CREATE DATABASE gore_dti OWNER gore_dti_app;
SQL