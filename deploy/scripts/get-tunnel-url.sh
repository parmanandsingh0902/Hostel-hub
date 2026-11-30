#!/usr/bin/env bash
# ===================================================================
# HostelHub — Cloudflare Quick Tunnel URL Discovery Script
# Extracts the assigned public HTTPS trycloudflare.com URL from container logs
# ===================================================================

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
COMPOSE_FILE="${REPO_ROOT}/docker-compose.prod.yml"

echo "=== [HostelHub] Cloudflare Quick Tunnel Discovery ==="

cd "${REPO_ROOT}"

# Check if tunnel container is running
if ! docker compose -f "${COMPOSE_FILE}" ps tunnel --status running --quiet >/dev/null 2>&1; then
  echo "Error: The 'tunnel' container is not running. Start it with start-production.sh first." >&2
  exit 1
fi

echo "--> Searching tunnel container logs for assigned public URL..."
RETRIES=15
COUNT=0
TUNNEL_URL=""

while [ $COUNT -lt $RETRIES ]; do
  TUNNEL_URL=$(docker compose -f "${COMPOSE_FILE}" logs tunnel 2>&1 | grep -o 'https://[-a-zA-Z0-9\.]*\.trycloudflare\.com' | tail -n 1 || true)
  if [ -n "${TUNNEL_URL}" ]; then
    break
  fi
  COUNT=$((COUNT + 1))
  sleep 2
done

if [ -z "${TUNNEL_URL}" ]; then
  echo "Error: Could not retrieve tunnel URL from logs. Check container logs directly:" >&2
  echo "  docker compose -f docker-compose.prod.yml logs tunnel" >&2
  exit 1
fi

echo ""
echo "==================================================================="
echo "  PUBLIC CLOUDFLARE TUNNEL URL: ${TUNNEL_URL}"
echo "==================================================================="
echo ""
echo "VERCEL CONFIGURATION INSTRUCTIONS:"
echo "1. Go to your Vercel Project Settings -> Environment Variables."
echo "2. Set or update the following variables:"
echo "     VITE_API_URL = ${TUNNEL_URL}"
echo "     VITE_WS_URL  = ${TUNNEL_URL}"
echo "3. Trigger a redeployment in Vercel to compile the new API URL."
echo "4. Once Vercel provides your frontend URL (e.g. https://hostel-hub.vercel.app),"
echo "   ensure .env on this server has:"
echo "     CORS_ALLOWED_ORIGINS=https://hostel-hub.vercel.app"
echo "     WS_ALLOWED_ORIGINS=https://hostel-hub.vercel.app"
echo "   and run: ./deploy/scripts/restart-production.sh backend"
echo "==================================================================="
