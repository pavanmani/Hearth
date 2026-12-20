#!/usr/bin/env bash
# One-time setup on the Ubuntu server. Run from the repo: sudo deploy/setup-server.sh you@github
# Needs: Tailscale installed and logged in, with HTTPS certificates enabled for the tailnet
# (admin console > DNS > HTTPS Certificates). Then run deploy/deploy.sh to install the app.
set -euo pipefail

LOGIN="${1:?Usage: sudo deploy/setup-server.sh <your Tailscale login, e.g. you@github>}"
HERE="$(cd "$(dirname "$0")" && pwd)"

[[ $EUID -eq 0 ]] || { echo "Run with sudo." >&2; exit 1; }
command -v tailscale >/dev/null || { echo "Install Tailscale first: https://tailscale.com/download/linux" >&2; exit 1; }

apt-get install -y sqlite3 rsync

id hearth >/dev/null 2>&1 || useradd --system --no-create-home --shell /usr/sbin/nologin hearth
install -d -o root -g root -m 755 /opt/hearth /opt/hearth-deploy
install -d -o hearth -g hearth -m 750 /var/lib/hearth /var/backups/hearth
install -d -o root -g hearth -m 750 /etc/hearth

if [[ ! -f /etc/hearth/hearth.env ]]; then
  echo "Auth__AllowedLogins__0=$LOGIN" > /etc/hearth/hearth.env
  chown root:hearth /etc/hearth/hearth.env
  chmod 640 /etc/hearth/hearth.env
fi

install -m 755 "$HERE/backup.sh" /opt/hearth-deploy/backup.sh
install -m 644 "$HERE/hearth.service" "$HERE/hearth-backup.service" "$HERE/hearth-backup.timer" /etc/systemd/system/
systemctl daemon-reload
systemctl enable hearth.service hearth-backup.timer
systemctl start hearth-backup.timer

# HTTPS on https://<this machine>.<tailnet>.ts.net, proxied to Hearth on localhost.
# Tailnet only: never use `tailscale funnel` for this, which would put it on the internet.
tailscale serve --bg 5080

echo "Set up. Now run deploy/deploy.sh (as your normal user) to build and start Hearth."
