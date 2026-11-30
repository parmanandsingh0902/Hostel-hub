#!/usr/bin/env bash
# ===================================================================
# HostelHub — Safe Production Restart Script
# Restarts production containers without altering persistent volumes
# ===================================================================

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
COMPOSE_FILE="${REPO_ROOT}/docker-compose.prod.yml"

TARGET_SERVICE="${1:-}"

cd "${REPO_ROOT}"

if [ -n "${TARGET_SERVICE}" ]; then
  echo "=== [HostelHub] Safely restarting service: ${TARGET_SERVICE} ==="
  docker compose -f "${COMPOSE_FILE}" restart "${TARGET_SERVICE}"
else
  echo "=== [HostelHub] Safely restarting all production services ==="
  docker compose -f "${COMPOSE_FILE}" restart
fi

echo "--> Current service status:"
docker compose -f "${COMPOSE_FILE}" ps
echo "=== Restart completed successfully ==="
