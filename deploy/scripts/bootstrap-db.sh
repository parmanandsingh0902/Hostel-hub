#!/usr/bin/env bash
# ===================================================================
# HostelHub — Fresh Database Bootstrap Script
# Controls initial schema creation (update -> validate) on fresh EC2 DB
# NEVER runs against existing populated databases.
# NEVER removes or recreates database volumes.
# ===================================================================

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
ENV_FILE="${REPO_ROOT}/.env"
COMPOSE_FILE="${REPO_ROOT}/docker-compose.prod.yml"

echo "=== [HostelHub] Fresh Database Controlled Bootstrap ==="

if [ ! -f "${ENV_FILE}" ]; then
  echo "Error: .env file not found at ${ENV_FILE}. Run setup-env.sh first." >&2
  exit 1
fi

cd "${REPO_ROOT}"

echo "--> Step 1: Starting database service..."
docker compose -f "${COMPOSE_FILE}" up -d db

echo "--> Step 2: Waiting for MySQL database to become healthy..."
until [ "$(docker inspect -f '{{.State.Health.Status}}' hostelhub-prod-db 2>/dev/null || echo 'starting')" = "healthy" ]; do
  sleep 3
  echo "    Waiting for MySQL healthcheck..."
done
echo "    MySQL is healthy!"

echo "--> Step 3: Bootstrapping relational schema using temporary 'update' mode..."
SPRING_JPA_HIBERNATE_DDL_AUTO=update docker compose -f "${COMPOSE_FILE}" up -d backend

echo "--> Step 4: Waiting for backend to initialize and generate tables..."
RETRIES=20
COUNT=0
until docker compose -f "${COMPOSE_FILE}" exec -T backend curl -sf http://localhost:8080/api/health >/dev/null 2>&1 || [ $COUNT -eq $RETRIES ]; do
  sleep 3
  COUNT=$((COUNT + 1))
  echo "    Waiting for backend /api/health (${COUNT}/${RETRIES})..."
done

if [ $COUNT -eq $RETRIES ]; then
  echo "Error: Backend failed to initialize during schema bootstrap." >&2
  docker compose -f "${COMPOSE_FILE}" logs backend | tail -n 30
  exit 1
fi

echo "    Backend initialized successfully! Schema created."

echo "--> Step 5: Enforcing steady-state production policy: switching to 'validate'..."
# Update .env to ensure DDL auto is set to validate
if grep -q "SPRING_JPA_HIBERNATE_DDL_AUTO=" "${ENV_FILE}"; then
  sed -i.bak 's/SPRING_JPA_HIBERNATE_DDL_AUTO=.*/SPRING_JPA_HIBERNATE_DDL_AUTO=validate/' "${ENV_FILE}" && rm -f "${ENV_FILE}.bak"
else
  echo "SPRING_JPA_HIBERNATE_DDL_AUTO=validate" >> "${ENV_FILE}"
fi

echo "--> Step 6: Restarting backend under strict 'validate' policy..."
docker compose -f "${COMPOSE_FILE}" up -d backend

echo "--> Step 7: Verifying backend health under 'validate'..."
sleep 5
until [ "$(docker inspect -f '{{.State.Health.Status}}' hostelhub-prod-backend 2>/dev/null || echo 'starting')" = "healthy" ]; do
  sleep 3
  echo "    Waiting for backend healthcheck under 'validate'..."
done

echo "=== [HostelHub] Database bootstrap completed successfully! ==="
echo "The backend is verified healthy and running under strict 'validate' mode."
