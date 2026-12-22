#!/usr/bin/env bash
# Usty на сервері — усе керування однією короткою командою (зручно у веб-консолі без вставки тексту).
#
#   bash scripts/usty.sh install   — один раз: далі можна писати просто `usty`
#   usty                           — меню з номерами
#   usty status                    — що запущено, останній бекап, автобекап, вільне місце
#   usty backup                    — бекап зараз (база + фото + .env -> backups/<дата>)
#   usty list                      — список бекапів
#   usty link [бекап]              — тимчасове посилання, щоб скачати бекап на комп'ютер (живе 30 хв)
#   usty unlink                    — прибрати всі тимчасові посилання одразу
#   usty restore <бекап|архів>     — відновити базу й фото (перед цим зберігає поточний стан)
#   usty auto on|off               — щоденний автобекап о 4:00
#   usty update                    — бекап + оновлення з GitHub + перезапуск
#   usty logs [backend|web|db]     — останні рядки логів
#   usty move-from <IP старого>    — переїзд: забрати все зі старого сервера й запустити тут
#   usty pack <файл>               — бекап одним архівом (для переїзду)
set -euo pipefail
ROOT="$(cd "$(dirname "$(readlink -f "$0")")/.." && pwd)"
cd "$ROOT"
C="${COMPOSE:-docker compose -f docker-compose.prod.yml}"
CRON_TAG="# usty-autobackup"
LINK_MINUTES=30

latest_backup() { ls -1dt backups/*/ 2>/dev/null | head -1 | sed 's:/$::' || true; }

# публічна IP-адреса цього сервера
my_ip() { ip -4 route get 1.1.1.1 | awk '{for (i = 1; i < NF; i++) if ($i == "src") print $(i + 1)}'; }

# перша адреса з SITE_ADDRESS (домен або sslip.io); ":80" -> IP
site() {
  local s
  s=$(grep -E '^SITE_ADDRESS=' .env 2>/dev/null | head -1 | cut -d= -f2- | cut -d, -f1 | tr -d " '\"")
  case "$s" in
    "" | :*) echo "http://$(my_ip)" ;;
    *) echo "https://$s" ;;
  esac
}

cmd_status() {
  echo "== Контейнери"
  $C ps --format 'table {{.Service}}\t{{.Status}}' 2>/dev/null || $C ps
  echo
  local b
  b=$(latest_backup)
  if [ -n "$b" ]; then
    echo "== Останній бекап: $b ($(du -sh "$b" | cut -f1)), усього бекапів: $(ls -1d backups/*/ | wc -l)"
    if [ -z "$(find "$b" -maxdepth 0 -mmin -$((60 * 48)))" ]; then
      echo "   ⚠️  Бекапу не було понад 2 доби — зробіть: usty backup"
    fi
  else
    echo "== Бекапів ще немає — зробіть: usty backup"
  fi
  if crontab -l 2>/dev/null | grep -q "$CRON_TAG"; then
    echo "== Автобекап: увімкнено (щодня о 4:00)"
  else
    echo "== Автобекап: ВИМКНЕНО — увімкнути: usty auto on"
  fi
  echo "== Диск: вільно $(df -h / | awk 'NR==2 {print $4}') з $(df -h / | awk 'NR==2 {print $2}')"
  echo "== Сайт: $(site)"
}

cmd_backup() { bash scripts/backup.sh; }

cmd_list() {
  if [ -z "$(latest_backup)" ]; then echo "Бекапів ще немає"; return; fi
  local i=1
  for b in $(ls -1dt backups/*/); do
    printf '%2d) %s  %s\n' "$i" "${b%/}" "$(du -sh "$b" | cut -f1)"
    i=$((i + 1))
  done
}

# номер зі списку (1 — найновіший) або шлях -> шлях до бекапу
resolve_backup() {
  local x="${1:-1}"
  if [[ "$x" =~ ^[0-9]+$ ]]; then
    ls -1dt backups/*/ 2>/dev/null | sed -n "${x}p" | sed 's:/$::' || true
  else
    echo "${x%/}"
  fi
}

cmd_pack() {
  local out="${1:?Вкажіть файл, напр. /root/usty-move.tar.gz}" b
  bash scripts/backup.sh >/dev/null
  b=$(latest_backup)
  (umask 077 && tar -czf "$out" -C "$b" .)
  echo "Архів готовий: $out ($(du -sh "$out" | cut -f1))"
}

cmd_link() {
  local b name tmp
  b=$(resolve_backup "${1:-}")
  if [ -z "${1:-}" ]; then
    bash scripts/backup.sh
    b=$(latest_backup)
  fi
  [ -n "$b" ] && [ -d "$b" ] || { echo "Немає такого бекапу. Список: usty list"; exit 1; }
  name="usty-$(basename "$b")-$(openssl rand -hex 6).tar.gz"
  tmp=$(mktemp)
  tar -czf "$tmp" -C "$b" .
  $C cp "$tmp" "web:/srv/$name"
  rm -f "$tmp"
  # саме себе прибере через LINK_MINUTES хвилин (або раніше: usty unlink)
  nohup bash -c "sleep $((LINK_MINUTES * 60)); cd '$ROOT' && $C exec -T web rm -f '/srv/$name'" >/dev/null 2>&1 &
  echo
  echo "Скачайте на комп'ютері (посилання діє $LINK_MINUTES хв):"
  echo
  echo "   $(site)/$name"
  echo
  echo "Усередині: база, фото і .env (секрети!) — зберігайте архів лише в себе."
  echo "Прибрати посилання раніше: usty unlink"
}

cmd_unlink() {
  $C exec -T web sh -c 'rm -f /srv/usty-*.tar.gz'
  echo "Тимчасові посилання прибрано"
}

cmd_restore() {
  local src
  src=$(resolve_backup "${1:?Вкажіть бекап: номер зі списку (usty list), папку або архів .tar.gz}")
  [ -e "$src" ] || { echo "Не знайдено: $src"; exit 1; }
  bash scripts/restore.sh "$src"
}

cmd_auto() {
  mkdir -p backups
  local line="0 4 * * * cd $ROOT && bash scripts/backup.sh >> $ROOT/backups/backup.log 2>&1 $CRON_TAG"
  case "${1:-}" in
    on)
      (crontab -l 2>/dev/null | grep -v "$CRON_TAG" || true; echo "$line") | crontab -
      echo "Автобекап увімкнено: щодня о 4:00, зберігаються останні 14 (лог: backups/backup.log)"
      ;;
    off)
      (crontab -l 2>/dev/null | grep -v "$CRON_TAG" || true) | crontab -
      echo "Автобекап вимкнено"
      ;;
    *) echo "usty auto on | usty auto off" ;;
  esac
}

cmd_update() {
  bash scripts/backup.sh
  git pull --ff-only
  $C up -d --build
  docker image prune -f >/dev/null
  echo "Оновлено. Перевірка: usty status"
}

cmd_logs() { $C logs --tail 60 "${1:-backend}"; }

# Переїзд: запускається на НОВОМУ сервері (Docker і git clone уже зроблені).
# Пароль root старого сервера питається один раз.
cmd_move_from() {
  local old="${1:?Вкажіть IP старого сервера: usty move-from 1.2.3.4}"
  local archive="/root/usty-move.tar.gz" new_ip
  local ssh_opts=(-o StrictHostKeyChecking=accept-new)

  # Ключ цього сервера записуємо на старий (пароль — один раз), далі всі підключення без пароля.
  # (Спільне фонове з'єднання ssh -fN обривається у веб-терміналах на кшталт Webuzo — тому ключ.)
  echo "1/5 [connect] $old"
  mkdir -p ~/.ssh && chmod 700 ~/.ssh
  [ -f ~/.ssh/id_ed25519 ] || ssh-keygen -q -t ed25519 -N "" -f ~/.ssh/id_ed25519
  if ! ssh "${ssh_opts[@]}" -o BatchMode=yes "root@$old" true 2>/dev/null; then
    echo "    -> root password of the OLD server / пароль root СТАРОГО сервера:"
    ssh "${ssh_opts[@]}" "root@$old" "mkdir -p ~/.ssh && chmod 700 ~/.ssh && cat >> ~/.ssh/authorized_keys" < ~/.ssh/id_ed25519.pub
  fi

  echo "2/5 [backup on old server] Роблю бекап на старому сервері"
  ssh "${ssh_opts[@]}" "root@$old" "cd ~/usty && git pull -q --ff-only && bash scripts/usty.sh pack $archive"
  scp "${ssh_opts[@]}" "root@$old:$archive" "$archive"
  ssh "${ssh_opts[@]}" "root@$old" "rm -f $archive"

  echo "3/5 [.env] Налаштування (.env) — зі старого, з адресою цього сервера"
  if [ -f .env ]; then
    echo "   .env тут уже є — лишаю його (старий збережено як .env.old)"
    tar -xzf "$archive" -O ./.env > .env.old 2>/dev/null || true
  else
    (umask 077 && tar -xzf "$archive" -O ./.env > .env)
  fi
  new_ip=$(my_ip)
  sed -i -E "s/[0-9]+-[0-9]+-[0-9]+-[0-9]+\.sslip\.io/${new_ip//./-}.sslip.io/" .env

  echo "4/5 [stop old] Зупиняю Usty на старому сервері (бот може працювати лише в одному місці)"
  ssh "${ssh_opts[@]}" "root@$old" "cd ~/usty && docker compose -f docker-compose.prod.yml down"

  echo "5/5 [build + restore] Запускаю тут і відновлюю дані (збірка 5–10 хв)"
  $C up -d --build
  YES=1 bash scripts/restore.sh "$archive"
  rm -f "$archive"

  echo
  echo "DONE / Готово! Що лишилося:"
  echo "  1. nic.ua: записи @ і www -> $new_ip"
  echo "  2. Перевірити сайт: https://${new_ip//./-}.sslip.io (і домен, коли оновиться DNS)"
  echo "  3. Увімкнути автобекап тут: usty auto on"
  echo "  4. Коли все працює — видалити старий сервер (дані на ньому лишилися як запасна копія)"
}

cmd_install() {
  chmod +x scripts/*.sh
  ln -sf "$ROOT/scripts/usty.sh" /usr/local/bin/usty
  echo "Готово: тепер можна писати просто  usty"
}

menu() {
  while true; do
    echo
    echo "======== Usty ========"
    echo " 1) Стан"
    echo " 2) Бекап зараз"
    echo " 3) Список бекапів"
    echo " 4) Посилання, щоб скачати бекап на комп'ютер"
    echo " 5) Відновити з бекапу"
    echo " 6) Автобекап щодня: увімкнути"
    echo " 7) Автобекап: вимкнути"
    echo " 8) Оновити додаток з GitHub"
    echo " 9) Логи бекенду"
    echo " 0) Вийти"
    read -r -p "Ваш вибір: " choice
    case "$choice" in
      1) cmd_status ;;
      2) cmd_backup ;;
      3) cmd_list ;;
      4) cmd_link ;;
      5) cmd_list; read -r -p "Номер бекапу: " n; [ -n "$n" ] && cmd_restore "$n" ;;
      6) cmd_auto on ;;
      7) cmd_auto off ;;
      8) cmd_update ;;
      9) cmd_logs backend ;;
      0 | q | "") return ;;
      *) echo "Немає такого пункту" ;;
    esac
  done
}

case "${1:-menu}" in
  menu) menu ;;
  status) cmd_status ;;
  backup) cmd_backup ;;
  list) cmd_list ;;
  link) cmd_link "${2:-}" ;;
  unlink) cmd_unlink ;;
  restore) cmd_restore "${2:-}" ;;
  auto) cmd_auto "${2:-}" ;;
  update) cmd_update ;;
  logs) cmd_logs "${2:-}" ;;
  move-from) cmd_move_from "${2:-}" ;;
  pack) cmd_pack "${2:-}" ;;
  install) cmd_install ;;
  *) sed -n '2,17p' "$0" | sed 's/^# \{0,1\}//' ;;
esac
