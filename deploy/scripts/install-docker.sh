#!/usr/bin/env bash
# ===================================================================
# HostelHub — Ubuntu 24.04 LTS Docker & Docker Compose Installer
# Installs official Docker Engine and Compose Plugin using official repos
# ===================================================================

set -euo pipefail

echo "=== [HostelHub] Installing Docker Engine & Docker Compose on Ubuntu 24.04 LTS ==="

# Check root or sudo
if [ "$EUID" -ne 0 ]; then
  echo "Error: This script must be run as root or with sudo." >&2
  exit 1
fi

# Update package index and install prerequisites
echo "--> Installing prerequisites (ca-certificates, curl, gnupg)..."
apt-get update -qq
apt-get install -y -qq ca-certificates curl gnupg lsb-release

# Add Docker's official GPG key
echo "--> Adding Docker official GPG key..."
install -m 0755 -d /etc/apt/keyrings
curl -fsSL https://download.docker.com/linux/ubuntu/gpg | gpg --dearmor -o /etc/apt/keyrings/docker.gpg --yes
chmod a+r /etc/apt/keyrings/docker.gpg

# Add Docker APT repository for Ubuntu 24.04
echo "--> Configuring Docker APT repository..."
UBUNTU_CODENAME=$(lsb_release -cs)
echo \
  "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.gpg] https://download.docker.com/linux/ubuntu \
  ${UBUNTU_CODENAME} stable" | tee /etc/apt/sources.list.d/docker.list > /dev/null

# Install Docker Engine, containerd, and Docker Compose plugin
echo "--> Installing Docker packages..."
apt-get update -qq
apt-get install -y -qq docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin

# Enable and start Docker systemd service
echo "--> Enabling and starting Docker service..."
systemctl enable docker
systemctl start docker

# Add invoking user to docker group if running under sudo
if [ -n "${SUDO_USER:-}" ] && [ "$SUDO_USER" != "root" ]; then
  echo "--> Adding user '${SUDO_USER}' to 'docker' group..."
  usermod -aG docker "$SUDO_USER"
  echo "    Note: User '${SUDO_USER}' must log out and log back in for docker group to take effect."
fi

# Verify installation
echo "--> Verifying Docker installation..."
docker --version
docker compose version

echo "=== [HostelHub] Docker & Docker Compose installation completed successfully! ==="
