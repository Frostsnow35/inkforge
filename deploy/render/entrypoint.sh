#!/bin/bash
# 墨坊 InkForge — Render 启动脚本
# Nginx 监听 Render 注入的 $PORT，反代 /api/ → Spring Boot:8080。
set -euo pipefail

PORT="${PORT:-10000}"

# 用 Render 注入的端口替换 Nginx 监听端口
sed -i "s/listen 80;/listen ${PORT};/" /etc/nginx/conf.d/inkforge.conf

# AES 主密钥固化到文件
KEY_FILE="/app/data/secret.key"
mkdir -p "$(dirname "$KEY_FILE")"
if [ -n "${INKFORGE_MASTER_KEY:-}" ]; then
  printf '%s' "$INKFORGE_MASTER_KEY" > "$KEY_FILE"
  chmod 600 "$KEY_FILE"
elif [ ! -s "$KEY_FILE" ]; then
  echo "[entrypoint] 未提供 INKFORGE_MASTER_KEY，应用将自动生成随机主密钥；" >&2
fi

echo "[entrypoint] 启动 Spring Boot（:8080）..."
java -XX:MaxRAMPercentage=60 -XX:+UseContainerSupport \
  -Dinkforge.security.key-file="$KEY_FILE" \
  -jar /app/app.jar &
JAVA_PID=$!

echo "[entrypoint] 启动 Nginx（:${PORT}，反代 /api/ → :8080）..."
nginx -g 'daemon off;' &
NGINX_PID=$!

trap 'kill $JAVA_PID $NGINX_PID 2>/dev/null || true' TERM INT

wait -n $JAVA_PID $NGINX_PID
STATUS=$?
kill $JAVA_PID $NGINX_PID 2>/dev/null || true
exit $STATUS