#!/usr/bin/env bash
# Build and (re)start Hearth with Docker Compose. Run from anywhere in the repo, after `git pull`.
#   deploy/deploy.sh            build the current code and start it
#   deploy/deploy.sh rollback   go back to the image that was running before the last deploy
set -euo pipefail

cd "$(dirname "$0")/.."
[[ -f .env ]] || { echo "Missing .env: cp .env.example .env and set HEARTH_TAILSCALE_LOGIN." >&2; exit 1; }
set -a; source .env; set +a
PORT="${HEARTH_PORT:-5080}"

if [[ "${1:-}" == rollback ]]; then
  docker image inspect hearth:previous >/dev/null 2>&1 || { echo "No previous image to roll back to." >&2; exit 1; }
  docker tag hearth:previous hearth:latest
  docker compose up -d --no-build hearth
else
  # Keep the image that's running now, so `rollback` can return to it.
  docker image inspect hearth:latest >/dev/null 2>&1 && docker tag hearth:latest hearth:previous
  docker compose build hearth
  docker compose --profile backup build backup
  docker compose up -d hearth
  docker image prune -f >/dev/null
fi

for _ in $(seq 1 30); do
  if curl -sf "http://127.0.0.1:$PORT/api/health" >/dev/null; then
    echo "Hearth is up on 127.0.0.1:$PORT."
    tailscale serve status 2>/dev/null | grep -o 'https://[^ ]*' | head -1 | sed 's/^/Open: /' || true
    exit 0
  fi
  sleep 1
done
echo "Hearth didn't come up. Check: docker compose logs --tail 50 hearth" >&2
exit 1
