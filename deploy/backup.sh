#!/usr/bin/env bash
set -euo pipefail

APP_DIR="${DAMULAB_APP_DIR:-/opt/damulab}"
BACKUP_DIR="${DAMULAB_BACKUP_DIR:-/var/backups/damulab}"
RETENTION_DAYS="${DAMULAB_BACKUP_RETENTION_DAYS:-14}"
STAMP="$(date -u +%Y%m%dT%H%M%SZ)"

# В копии лежат персональные данные, поэтому файлы доступны только root.
umask 077
mkdir -p "$BACKUP_DIR"
cd "$APP_DIR"

# Два запуска одновременно не нужны: второй сразу завершится с ошибкой.
exec 9> "$BACKUP_DIR/.lock"
flock -n 9 || { echo "Backup is already running" >&2; exit 1; }

# Сначала пишем в один временный файл: оборванная копия не должна выглядеть готовой.
# Имя постоянное, поэтому остаток после сбоя просто перезапишется следующим запуском.
PARTIAL="$BACKUP_DIR/.in-progress"

COMPOSE=(docker compose --env-file .env.prod -f docker-compose.prod.yml)
"${COMPOSE[@]}" exec -T postgres \
  sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" --format=custom' \
  > "$PARTIAL"
# Проверяем, что оглавление дампа читается.
"${COMPOSE[@]}" exec -T postgres pg_restore --list < "$PARTIAL" > /dev/null
mv "$PARTIAL" "$BACKUP_DIR/database-$STAMP.dump"

for NAME in lecture-attachments lecture-images question-images subject-icons; do
  VOLUME="damulab_$NAME"
  # Без проверки docker run сам создал бы пустой volume вместо отсутствующего.
  if ! docker volume inspect "$VOLUME" > /dev/null 2>&1; then
    echo "Volume $VOLUME not found, skipped" >&2
    continue
  fi
  docker run --rm -v "$VOLUME":/source:ro alpine:3.20 \
    tar -czf - -C /source . > "$PARTIAL"
  tar -tzf "$PARTIAL" > /dev/null
  mv "$PARTIAL" "$BACKUP_DIR/$NAME-$STAMP.tar.gz"
done

# Старые копии удаляются только после успешного создания новых.
find "$BACKUP_DIR" -maxdepth 1 -type f \
  \( -name 'database-*.dump' -o -name '*-*.tar.gz' \) \
  -mtime "+$RETENTION_DAYS" -delete

echo "Backup created in $BACKUP_DIR ($STAMP)"
