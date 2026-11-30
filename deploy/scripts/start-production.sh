#!/usr/bin/env bash
# ===================================================================
# HostelHub — Production Stack Startup Script
# Builds images and starts all production services (db, backend, nginx, tunnel)
# ===================================================================

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
ENV_FILE="${REPO_ROOT}/.env"
COMPOSE_FILE="${REPO_ROOT}/docker-compose.prod.yml"

echo "=== [HostelHub] Starting Production Multi-Container Stack ==="

if [ ! -f "${ENV_FILE}" ]; then
  echo "Error: .env file not found at ${ENV_FILE}. Run setup-env.sh first." >&2
  exit 1
fi

cd "${REPO_ROOT}"

echo "--> Step 1: Building production containers..."
docker compose -f "${COMPOSE_FILE}" build

echo "--> Step 2: Starting production containers in background..."
docker compose -f "${COMPOSE_FILE}" up -d

echo "--> Step 3: Waiting for services to reach healthy state..."
sleep 5

echo "--> Service status:"
docker compose -f "${COMPOSE_FILE}" ps

echo ""
"${SCRIPT_DIR}/get-tunnel-url.sh"
