#!/bin/sh
# Runs inside the backup container (deploy/backup.Dockerfile), with Hearth's volume at /data and
# the host's backup folder at /backups. Makes a consistent copy of the live database (safe while
# Hearth is running), checks it, compresses it and keeps the newest $KEEP.
set -eu

DB=/data/hearth.db
KEEP="${KEEP:-14}"

# Never let sqlite3 create an empty database here: that would be owned by root, not the app.
[ -f "$DB" ] || { echo "No database at $DB yet: start Hearth first." >&2; exit 1; }

target="/backups/hearth-$(date +%F-%H%M%S).db"
sqlite3 "$DB" ".backup '$target'"

# Opening the database may have created its -wal/-shm files as root; give them back to the app.
owner="$(stat -c %u:%g "$DB")"
for f in "$DB-wal" "$DB-shm"; do [ -e "$f" ] && chown "$owner" "$f"; done

[ "$(sqlite3 "$target" 'PRAGMA integrity_check;')" = ok ] || { echo "Backup $target failed its integrity check." >&2; rm -f "$target"; exit 1; }
gzip "$target"
# Owned by whoever owns the backup folder on the host, so you can manage the files without sudo.
chown "$(stat -c %u:%g /backups)" "$target.gz"

ls -1t /backups/hearth-*.db.gz | tail -n +"$((KEEP + 1))" | xargs -r rm --
echo "Backed up to $(basename "$target").gz"
