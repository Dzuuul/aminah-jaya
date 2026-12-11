#!/bin/bash
# Atur atau reset password admin CMS di VPS.
# Pemakaian: ./set-admin-password.sh <email-admin>
# Password diketik tersembunyi lalu dikirim lewat stdin ke container, jadi tidak muncul
# di layar, riwayat shell, maupun daftar proses di VPS.
set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"
if [ -f .env ]; then
  set -a
  source .env
  set +a
fi

APP_NAME="api-cms-aminah-jaya"
VPS_IP=${VPS_IP:-$SSH_HOST}
VPS_USER=${VPS_USER:-$SSH_USER}
EMAIL="$1"

if [ -z "$EMAIL" ]; then
  echo "Pemakaian: $0 <email-admin>"
  exit 1
fi
if [ -z "$VPS_IP" ] || [ -z "$VPS_USER" ]; then
  echo "❌ Error: SSH_HOST/SSH_USER (atau VPS_IP/VPS_USER) tidak ditemukan di .env"
  exit 1
fi

SSH_OPTS=""
if [ -n "${SSH_KEY_PATH:-}" ]; then
  SSH_OPTS="-i ${SSH_KEY_PATH/#\~/$HOME}"
fi

read -rsp "Password baru untuk $EMAIL (minimal 8 karakter): " PASSWORD; echo
read -rsp "Ulangi password: " CONFIRM; echo
if [ "$PASSWORD" != "$CONFIRM" ]; then
  echo "❌ Password tidak sama."
  exit 1
fi

printf '%s\n' "$PASSWORD" | ssh $SSH_OPTS "$VPS_USER@$VPS_IP" \
  "docker exec -i $APP_NAME ./$APP_NAME set-admin-password $(printf '%q' "$EMAIL")"
