#!/bin/bash
# 墨坊 InkForge — Hugging Face Spaces 启动脚本
# 职责：
#   1) 若未提供外部数据库，则在容器内启动 MySQL 并完成建库建用户；
#   2) 固化 AES 主密钥到文件；
#   3) 拉起 Spring Boot 与 Nginx（Nginx 为容器主进程，监听 7860）。
set -euo pipefail

DATA_DIR="/var/lib/mysql"
SOCK="/var/run/mysqld/mysqld.sock"
mkdir -p /var/run/mysqld

# ---- 判断是否需要内嵌数据库 ----
USE_EMBEDDED_DB=0
if [ -z "${SPRING_DATASOURCE_URL:-}" ] && [ -z "${MYSQL_ADDRESS:-}" ]; then
  USE_EMBEDDED_DB=1
fi

MYSQL_PID=""
if [ "$USE_EMBEDDED_DB" = "1" ]; then
  echo "[entrypoint] 未检测到外部数据库，启动容器内嵌 MySQL ..."
  mkdir -p "$DATA_DIR" /var/run/mysqld
  chown -R mysql:mysql "$DATA_DIR" /var/run/mysqld || true

  if [ ! -d "$DATA_DIR/mysql" ]; then
    echo "[entrypoint] 首次启动，初始化 MySQL 数据目录 ..."
    mysqld --initialize-insecure --user=mysql --datadir="$DATA_DIR"
  fi

  mysqld --user=mysql --datadir="$DATA_DIR" --socket="$SOCK" --bind-address=127.0.0.1 &
  MYSQL_PID=$!

  echo "[entrypoint] 等待 MySQL 就绪 ..."
  READY=0
  for _ in $(seq 1 90); do
    if mysqladmin --socket="$SOCK" -u root ping >/dev/null 2>&1; then READY=1; break; fi
    sleep 2
  done
  if [ "$READY" != "1" ]; then
    echo "[entrypoint] MySQL 启动失败，退出。" >&2
    exit 1
  fi

  DB_PWD="${INKFORGE_DB_PWD:-inkforge}"
  mysql --socket="$SOCK" -u root <<SQL
CREATE DATABASE IF NOT EXISTS inkforge CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER IF NOT EXISTS 'inkforge'@'%' IDENTIFIED BY '${DB_PWD}';
ALTER USER 'inkforge'@'%' IDENTIFIED BY '${DB_PWD}';
GRANT ALL PRIVILEGES ON inkforge.* TO 'inkforge'@'%';
FLUSH PRIVILEGES;
SQL

  export SPRING_DATASOURCE_URL="jdbc:mysql://127.0.0.1:3306/inkforge?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true"
  export SPRING_DATASOURCE_USERNAME="inkforge"
  export SPRING_DATASOURCE_PASSWORD="${DB_PWD}"
  echo "[entrypoint] 内嵌 MySQL 就绪（库：inkforge）。"
fi

# ---- AES 主密钥：从环境变量固化到文件 ----
KEY_FILE="/app/data/secret.key"
mkdir -p "$(dirname "$KEY_FILE")"
if [ -n "${INKFORGE_MASTER_KEY:-}" ]; then
  printf '%s' "$INKFORGE_MASTER_KEY" > "$KEY_FILE"
  chmod 600 "$KEY_FILE"
elif [ ! -s "$KEY_FILE" ]; then
  echo "[entrypoint] 未提供 INKFORGE_MASTER_KEY，应用将自动生成随机主密钥；" >&2
  echo "[entrypoint] 注意：Space 重建后密钥变化会导致已存 Provider Key 无法解密。" >&2
fi

echo "[entrypoint] 启动 Spring Boot（:8080）..."
java -XX:MaxRAMPercentage=70 -XX:+UseContainerSupport \
  -Dinkforge.security.key-file="$KEY_FILE" \
  -jar /app/app.jar &
JAVA_PID=$!

echo "[entrypoint] 启动 Nginx（:7860，反代 /api/ → :8080）..."
nginx -g 'daemon off;' &
NGINX_PID=$!

trap 'kill $JAVA_PID $NGINX_PID ${MYSQL_PID:-} 2>/dev/null || true' TERM INT

# 任一进程退出即结束容器，交由平台重启
wait -n $JAVA_PID $NGINX_PID
STATUS=$?
kill $JAVA_PID $NGINX_PID ${MYSQL_PID:-} 2>/dev/null || true
exit $STATUS