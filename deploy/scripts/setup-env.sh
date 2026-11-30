#!/usr/bin/env bash
# ===================================================================
# HostelHub — Production Environment Configuration Setup Script
# Generates a hardened .env file with cryptographically secure secrets
# ===================================================================

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
ENV_FILE="${REPO_ROOT}/.env"

echo "=== [HostelHub] Production Environment Setup (.env) ==="

if [ -f "${ENV_FILE}" ]; then
  echo "Notice: .env file already exists at ${ENV_FILE}."
  echo "To prevent accidental secret or configuration loss, this script will NOT overwrite an existing .env."
  echo "If you wish to re-generate it, manually remove or backup your existing .env file first."
  exit 0
fi

# Ensure openssl is available for cryptographic random generation
if ! command -v openssl >/dev/null 2>&1; then
  echo "Error: 'openssl' command is required to generate cryptographically secure secrets." >&2
  exit 1
fi

echo "--> Generating cryptographically secure JWT signing secret (256-bit+)..."
JWT_SECRET=$(openssl rand -hex 32)

echo "--> Generating strong database passwords..."
MYSQL_PASS=$(openssl rand -base64 24 | tr -dc 'a-zA-Z0-9' | head -c 20)
MYSQL_ROOT_PASS=$(openssl rand -base64 24 | tr -dc 'a-zA-Z0-9' | head -c 24)

# Default origins (placeholder until Vercel URL is known)
DEFAULT_VERCEL_ORIGIN="https://hostelhub.vercel.app"

echo "--> Writing hardened .env configuration..."
cat <<EOF > "${ENV_FILE}"
# ===================================================================
# HostelHub Production Environment Configuration (.env)
# Generated automatically by deploy/scripts/setup-env.sh
# DO NOT COMMIT THIS FILE TO VERSION CONTROL
# ===================================================================

# -------------------------------------------------------------------
# MySQL Database Settings
# -------------------------------------------------------------------
MYSQL_DATABASE=hostelhub
MYSQL_USER=hostelhub_user
MYSQL_PASSWORD=${MYSQL_PASS}
MYSQL_ROOT_PASSWORD=${MYSQL_ROOT_PASS}

# -------------------------------------------------------------------
# Hibernate Schema Validation Policy
# Steady-state production MUST use 'validate'.
# Use deploy/scripts/bootstrap-db.sh for one-time initial table creation.
# -------------------------------------------------------------------
SPRING_JPA_HIBERNATE_DDL_AUTO=validate

# -------------------------------------------------------------------
# JWT Security Settings
# -------------------------------------------------------------------
JWT_SECRET=${JWT_SECRET}
JWT_EXPIRATION_MS=86400000

# -------------------------------------------------------------------
# Active Spring Profile
# -------------------------------------------------------------------
SPRING_PROFILES_ACTIVE=prod

# -------------------------------------------------------------------
# Allowed Origins (CORS & WebSocket)
# UPDATE THESE TO YOUR ACTUAL VERCEL FRONTEND DOMAIN AFTER DEPLOYMENT
# -------------------------------------------------------------------
CORS_ALLOWED_ORIGINS=${DEFAULT_VERCEL_ORIGIN}
WS_ALLOWED_ORIGINS=${DEFAULT_VERCEL_ORIGIN}
EOF

# Set strict read/write permissions for current user only
chmod 600 "${ENV_FILE}"

echo "--> Created ${ENV_FILE} with strict 600 file permissions."
echo "=== Setup complete! ==="
echo "NEXT STEP: After your frontend is deployed to Vercel, edit .env to update:"
echo "  CORS_ALLOWED_ORIGINS=https://<your-project>.vercel.app"
echo "  WS_ALLOWED_ORIGINS=https://<your-project>.vercel.app"
