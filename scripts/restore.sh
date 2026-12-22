#!/usr/bin/env bash
# Відновлення на сервері з:
#   - папки, де лежать db.dump і uploads.tar.gz (бекап із backups/<дата> або експорт з scripts/export-local.ps1)
#   - або архіву usty-*.tar.gz (з `usty link` / `usty pack`)
#   bash scripts/restore.sh backups/20261216-0400
#   bash scripts/restore.sh usty-move.tar.gz
# УВАГА: поточна база на сервері ЗАМІНЮЄТЬСЯ вмістом бекапу.
# Перед цим поточний стан автоматично зберігається в backups/ (на випадок, якщо відновили не те).
# YES=1 — не питати підтвердження (для скриптів).
set -euo pipefail
cd "$(dirname "$(readlink -f "$0")")/.."
C="${COMPOSE:-docker compose -f docker-compose.prod.yml}"
UPLOADS="${UPLOADS:-data/uploads}"   # та сама папка, що змонтована в бекенд (docker-compose.prod.yml)
SRC="${1:?Вкажіть папку з db.dump і uploads.tar.gz або архів .tar.gz}"

DIR="$SRC"
if [ -f "$SRC" ]; then
  DIR=$(mktemp -d)
  trap 'rm -rf "$DIR"' EXIT
  tar -xzf "$SRC" -C "$DIR"
fi
[ -f "$DIR/db.dump" ] || { echo "Немає db.dump у $SRC"; exit 1; }

if [ "${YES:-}" != "1" ]; then
  read -r -p "База на сервері буде замінена даними з $SRC. Продовжити? (yes/no) " answer
  [ "$answer" = "yes" ] || { echo "Скасовано"; exit 1; }
fi

$C up -d db
until $C exec -T db pg_isready -U planning -d planning >/dev/null 2>&1; do sleep 1; done

# страховка: зберегти те, що є зараз (якщо в базі вже щось є)
if $C exec -T db psql -U planning -d planning -tAc "select 1 from information_schema.tables where table_name='users'" 2>/dev/null | grep -q 1; then
  echo "Спершу зберігаю поточний стан..."
  bash scripts/backup.sh
fi

$C stop backend >/dev/null 2>&1 || true
$C exec -T db psql -q -U planning -d postgres -c "drop database if exists planning" -c "create database planning"
$C exec -T db pg_restore -U planning -d planning --no-owner --no-acl < "$DIR/db.dump"

if [ -f "$DIR/uploads.tar.gz" ]; then
  mkdir -p "$UPLOADS"
  tar -xzf "$DIR/uploads.tar.gz" -C "$UPLOADS"
fi

$C up -d
echo "Готово: база й фото відновлені, бекенд перезапущено"
