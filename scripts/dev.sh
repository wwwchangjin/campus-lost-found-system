#!/usr/bin/env bash
# Run in Bash (Git Bash on Windows) from any directory.
set -euo pipefail
cd "$(dirname "$0")/.."
export MSYS_NO_PATHCONV=1
mkdir -p .local/tls
if [[ ! -f .local/dev.env ]]; then
  (umask 077; echo "DB_PASSWORD=$(openssl rand -hex 24)" > .local/dev.env)
fi
if ! grep -q "^DEV_PASSWORD=" .local/dev.env; then
  echo "DEV_PASSWORD=$(openssl rand -hex 12)" >> .local/dev.env
fi
if ! grep -q '^EVIDENCE_ACCESS_KEY=' .local/dev.env; then
  echo "EVIDENCE_ACCESS_KEY=$(openssl rand -hex 12)" >> .local/dev.env
fi
if ! grep -q '^EVIDENCE_SECRET_KEY=' .local/dev.env; then
  echo "EVIDENCE_SECRET_KEY=$(openssl rand -hex 24)" >> .local/dev.env
fi
if ! openssl x509 -checkend 86400 -noout -in .local/tls/cert.pem >/dev/null 2>&1 || [[ ! -s .local/tls/key.pem ]]; then
  (umask 077; openssl req -x509 -newkey rsa:2048 -nodes -days 30 -subj '/CN=localhost' \
    -addext 'subjectAltName=DNS:localhost,IP:127.0.0.1' -keyout .local/tls/key.pem -out .local/tls/cert.pem)
fi
set -a
source .local/dev.env
set +a
compose() { docker compose --env-file .local/dev.env "$@"; }
case "${1:-up}" in
  init) exit 0 ;;
  db) compose up -d --wait db; exit 0 ;;
  api) cd backend; exec mvn spring-boot:run -Dspring-boot.run.profiles=local ;;
  down) compose down; exit 0 ;;
  up)
    # Container builds keep host dependencies and generated files separate.
    root=$(pwd)
    if command -v cygpath >/dev/null; then root=$(cygpath -m "$root"); fi
    docker run --rm -v "$root/backend:/src" -v campus-maven:/root/.m2 -w /src \
      maven:3.9-eclipse-temurin-21 mvn -B -ntp -DskipTests package
    docker run --rm -v "$root/frontend:/src" -v /src/node_modules -v campus-npm:/root/.npm -w /src \
      node:22-alpine sh -ec 'npm ci --no-fund --no-audit && npm run build'
    ;;
  serve) test -f backend/target/app.jar && test -f frontend/dist/index.html || exit 1 ;;
  *) echo "Usage: bash scripts/dev.sh [up|init|db|api|serve|down]" >&2; exit 2 ;;
esac
compose up -d --force-recreate api web
for i in {1..90}; do
  if [[ $(curl -ks -m 3 -o /dev/null -w '%{http_code}' -H 'Accept: application/json' https://127.0.0.1:8443/api/v1/auth/me) == 401 ]]; then
    echo 'https://127.0.0.1:8443'
    exit 0
  fi
  sleep 1
done
compose logs --tail 50
exit 1
