#!/usr/bin/env bash
set -euo pipefail

APP_PORT="${PORT:-80}"

sed -ri "s/Listen [0-9]+/Listen ${APP_PORT}/g" /etc/apache2/ports.conf
sed -ri "s/<VirtualHost \*:[0-9]+>/<VirtualHost *:${APP_PORT}>/g" /etc/apache2/sites-available/000-default.conf

mkdir -p /var/www/html/storage
chown -R www-data:www-data /var/www/html/storage

if ! php /var/www/html/docker/bootstrap_db.php; then
  echo "[Entrypoint] Cảnh báo: chưa khởi tạo xong DB (có thể MySQL chưa gắn biến môi trường), Apache vẫn khởi động."
fi

exec apache2-foreground
