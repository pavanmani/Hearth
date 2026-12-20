#!/usr/bin/env bash
# Build and (re)install Hearth on this server: deploy/deploy.sh
# Needs Node (see frontend/.nvmrc) and the .NET 10 SDK; asks for sudo to install and restart.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
OUT="$ROOT/build/publish"

echo "== Frontend"
(cd "$ROOT/frontend" && npm ci && npm run build)

echo "== Backend"
rm -rf "$OUT"
dotnet publish "$ROOT/backend/Hearth.Api" -c Release --use-current-runtime --self-contained -o "$OUT"
cp -r "$ROOT/frontend/dist" "$OUT/wwwroot"

echo "== Install"
sudo install -m 755 "$ROOT/deploy/backup.sh" /opt/hearth-deploy/backup.sh
sudo rsync -a --delete "$OUT/" /opt/hearth/
sudo systemctl restart hearth

for _ in $(seq 1 20); do
  if curl -sf http://127.0.0.1:5080/api/health >/dev/null; then
    echo "Hearth is up: $(tailscale serve status 2>/dev/null | grep -o 'https://[^ ]*' | head -1)"
    exit 0
  fi
  sleep 1
done
echo "Hearth didn't come up. Check: journalctl -u hearth -n 50" >&2
exit 1
