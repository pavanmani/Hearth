# Backup job for Hearth's SQLite volume: docker compose run --rm backup
FROM alpine:3
RUN apk add --no-cache sqlite gzip
COPY backup.sh /usr/local/bin/backup.sh
RUN chmod +x /usr/local/bin/backup.sh
ENTRYPOINT ["/usr/local/bin/backup.sh"]
