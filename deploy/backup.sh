#!/usr/bin/env bash
# Consistent copy of the live SQLite database (safe while Hearth is running), keeping the newest 14.
# Copy /var/backups/hearth somewhere off this disk too: a backup on the same drive dies with it.
set -euo pipefail

DB=/var/lib/hearth/hearth.db
DIR=/var/backups/hearth
KEEP=14

target="$DIR/hearth-$(date +%F-%H%M).db"
sqlite3 "$DB" ".backup '$target'"
sqlite3 "$target" "PRAGMA integrity_check;" | grep -qx ok || { echo "Backup $target failed integrity check" >&2; exit 1; }
gzip "$target"

ls -1t "$DIR"/hearth-*.db.gz | tail -n +$((KEEP + 1)) | xargs -r rm --
echo "Backed up to $target.gz"
