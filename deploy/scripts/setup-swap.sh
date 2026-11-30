#!/usr/bin/env bash
# ===================================================================
# HostelHub — 2 GB Linux Swap Setup Script for Ubuntu 24.04 LTS
# ===================================================================

set -euo pipefail

echo "=== [HostelHub] Configuring 2 GB Swap File for t3.small ==="

if [ "$EUID" -ne 0 ]; then
  echo "Error: This script must be run as root or with sudo." >&2
  exit 1
fi

if grep -q '/swapfile' /proc/swaps 2>/dev/null; then
  echo "Notice: Swap file is already active:"
  swapon --show
  exit 0
fi

echo "--> Allocating 2 GB swapfile..."
fallocate -l 2G /swapfile || dd if=/dev/zero of=/swapfile bs=1M count=2048

echo "--> Setting secure permissions (chmod 600)..."
chmod 600 /swapfile

echo "--> Initializing swap area..."
mkswap /swapfile

echo "--> Activating swapfile..."
swapon /swapfile

echo "--> Persisting swap configuration in /etc/fstab..."
if ! grep -q '/swapfile' /etc/fstab; then
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

echo "--> Tuning swappiness to 10 (optimizes physical RAM usage)..."
sysctl vm.swappiness=10
if ! grep -q 'vm.swappiness' /etc/sysctl.conf; then
  echo 'vm.swappiness=10' >> /etc/sysctl.conf
else
  sed -i.bak 's/vm.swappiness=.*/vm.swappiness=10/' /etc/sysctl.conf && rm -f /etc/sysctl.conf.bak
fi

echo "--> Swap configuration verified:"
free -h
echo "=== [HostelHub] 2 GB Swap configured successfully! ==="
