#!/bin/sh
# Ổ đĩa gắn vào STORAGE_DIR (Render Disk, Docker volume) có thể thuộc root: trao thư mục gốc cho user "app"
# (không chown -R: thư mục con do chính app tạo ra nên đã đúng chủ), rồi chạy Java bằng user "app".
set -e
dir="${STORAGE_DIR:-/data/media}"
if [ "$(id -u)" = "0" ]; then
  mkdir -p "$dir"
  chown app:app "$dir"
  exec su-exec app sh -c 'exec java $JAVA_OPTS -jar /app/app.jar'
fi
exec sh -c 'exec java $JAVA_OPTS -jar /app/app.jar'
