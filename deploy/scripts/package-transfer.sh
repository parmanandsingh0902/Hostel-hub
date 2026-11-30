#!/usr/bin/env bash
# ===================================================================
# HostelHub — Local Deployment Package Bundler (Option B: Direct Transfer)
# Bundles required backend and deployment files into a compressed tarball
# Excludes target/, node_modules/, Git history, and local credentials.
# ===================================================================

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
ARCHIVE_NAME="${REPO_ROOT}/hostelhub-deploy.tar.gz"

echo "=== [HostelHub] Bundling Deployment Package for Direct Transfer (Option B) ==="

cd "${REPO_ROOT}"

rm -f "${ARCHIVE_NAME}"

echo "--> Archiving Backend, deploy/, docker-compose.prod.yml, and .env.example..."
tar \
  --exclude='Backend/target' \
  --exclude='Backend/.mvn' \
  --exclude='Frontend' \
  --exclude='node_modules' \
  --exclude='.git' \
  --exclude='.env' \
  --exclude='*.log' \
  --exclude='.DS_Store' \
  -czf "${ARCHIVE_NAME}" \
  Backend \
  deploy \
  docker-compose.prod.yml \
  .env.example

ARCHIVE_SIZE=$(ls -lh "${ARCHIVE_NAME}" | awk '{print $5}')
echo "--> Created archive: ${ARCHIVE_NAME} (${ARCHIVE_SIZE})"
echo ""
echo "TRANSFER INSTRUCTIONS:"
echo "Copy the archive to your EC2 instance:"
echo "  scp -i /path/to/your-key.pem ${ARCHIVE_NAME} ubuntu@<EC2-PUBLIC-IP>:~/"
echo ""
echo "Extract on your EC2 instance:"
echo "  ssh -i /path/to/your-key.pem ubuntu@<EC2-PUBLIC-IP> 'tar -xzf hostelhub-deploy.tar.gz'"
echo "=== Bundling complete! ==="
