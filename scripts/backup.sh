#!/usr/bin/env bash
# Бекап на сервері: база (pg_dump) + усі фото + .env -> backups/<дата>/
#   bash scripts/backup.sh          (або: usty backup)
# Зберігає останні 14 бекапів. Щоденно о 4:00 — usty auto on.
set -euo pipefail
cd "$(dirname "$(readlink -f "$0")")/.."
C="${COMPOSE:-docker compose -f docker-compose.prod.yml}"
UPLOADS="${UPLOADS:-data/uploads}"   # та сама папка, що змонтована в бекенд (docker-compose.prod.yml)
umask 077                            # у бекапі секрети — читає лише root

OUT="backups/$(date +%Y%m%d-%H%M%S)"
mkdir -p "$OUT" "$UPLOADS"
$C exec -T db pg_dump -U planning -d planning -Fc > "$OUT/db.dump"
tar -czf "$OUT/uploads.tar.gz" -C "$UPLOADS" .
[ -f .env ] && cp .env "$OUT/.env"   # з цим бекапом сервер піднімається будь-де без ручного налаштування
echo "Бекап готовий: $OUT ($(du -sh "$OUT" | cut -f1))"

ls -1dt backups/*/ | tail -n +15 | xargs -r rm -rf
