#!/usr/bin/env bash
# ===================================================================
# HostelHub — Production Health Inspection Script
# Verifies container health, internal gateway, and public tunnel access
# ===================================================================

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
COMPOSE_FILE="${REPO_ROOT}/docker-compose.prod.yml"

echo "=== [HostelHub] Production Stack Health Check ==="

cd "${REPO_ROOT}"

# Check Docker Compose status
echo "--> 1. Container Status:"
docker compose -f "${COMPOSE_FILE}" ps

echo ""
echo "--> 2. Healthcheck Inspections:"
for svc in db backend nginx; do
  cname=$(docker compose -f "${COMPOSE_FILE}" ps -q "$svc" 2>/dev/null || true)
  if [ -n "$cname" ]; then
    hstatus=$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}no-healthcheck{{end}}' "$cname" 2>/dev/null || echo "not-found")
    echo "    Service '$svc': ${hstatus}"
  else
    echo "    Service '$svc': NOT RUNNING"
  fi
done

echo ""
echo "--> 3. Backend REST Health Endpoint (/api/health via Nginx):"
if docker compose -f "${COMPOSE_FILE}" exec -T nginx wget -qO- http://localhost:80/api/health 2>/dev/null; then
  echo ""
  echo "    Backend is UP and responding via Nginx gateway."
else
  echo "    Warning: Could not reach /api/health through Nginx gateway."
fi

echo ""
echo "--> 4. Active Cloudflare Public Tunnel URL:"
TUNNEL_URL=$(docker compose -f "${COMPOSE_FILE}" logs tunnel 2>&1 | grep -o 'https://[-a-zA-Z0-9\.]*\.trycloudflare\.com' | tail -n 1 || true)
if [ -n "${TUNNEL_URL}" ]; then
  echo "    Tunnel URL: ${TUNNEL_URL}"
  echo "    Testing external public probe: curl -sI ${TUNNEL_URL}/api/health ..."
  HTTP_CODE=$(curl -s -o /dev/null -w "%{http_code}" --max-time 10 "${TUNNEL_URL}/api/health" || echo "failed")
  echo "    External HTTP status code: ${HTTP_CODE}"
else
  echo "    Tunnel URL not detected in logs."
fi

echo ""
echo "=== Health check inspection completed ==="
