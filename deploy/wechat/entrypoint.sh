#!/bin/bash
# 微信云托管启动脚本
# 职责：把平台注入的密钥/数据库变量转成应用配置，拉起后端与 Nginx。

set -e

KEY_FILE="/app/data/secret.key"
mkdir -p "$(dirname "$KEY_FILE")"

# ---- AES 主密钥：从环境变量固化到文件 ----
# INKFORGE_MASTER_KEY 为 Base64 编码的 32 字节密钥（用户自行生成，不落代码库）。
# 容器重建后由同一环境变量重写，避免旧密文解不开。
if [ -n "${INKFORGE_MASTER_KEY:-}" ]; then
  printf '%s' "$INKFORGE_MASTER_KEY" > "$KEY_FILE"
  chmod 600 "$KEY_FILE"
elif [ ! -s "$KEY_FILE" ]; then
  echo "[entrypoint] 未提供 INKFORGE_MASTER_KEY，应用将自动生成随机主密钥；" >&2
  echo "[entrypoint] 注意：容器重建后密钥变化会导致已存 Provider Key 无法解密。" >&2
fi

# ---- 数据库：平台 MySQL 环境变量 → Spring Boot 数据源 ----
# 微信云托管 MySQL 模板注入 MYSQL_ADDRESS / MYSQL_USERNAME / MYSQL_PASSWORD。
# 本项目 application.yml 用 SPRING_DATASOURCE_*，此处做映射。
if [ -n "${MYSQL_ADDRESS:-}" ]; then
  case "$MYSQL_ADDRESS" in
    jdbc:*) DB_URL="$MYSQL_ADDRESS" ;;
    *:*)    DB_URL="jdbc:mysql://${MYSQL_ADDRESS}/inkforge?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true" ;;
    *)      DB_URL="jdbc:mysql://${MYSQL_ADDRESS}:3306/inkforge?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true" ;;
  esac
  export SPRING_DATASOURCE_URL="$DB_URL"
fi
if [ -n "${MYSQL_USERNAME:-}" ]; then export SPRING_DATASOURCE_USERNAME="$MYSQL_USERNAME"; fi
if [ -n "${MYSQL_PASSWORD:-}" ]; then export SPRING_DATASOURCE_PASSWORD="$MYSQL_PASSWORD"; fi

# 兜底：若平台未注入用户名，用应用默认 inkforge
export SPRING_DATASOURCE_USERNAME="${SPRING_DATASOURCE_USERNAME:-inkforge}"

echo "[entrypoint] 启动 Spring Boot（:8080）..."
# 用 JVM 系统属性显式指定密钥路径：Spring Boot  relaxed binding 下
# INKFORGE_SECURITY_KEY_FILE 会映射到 inkforge.security.key.file（多一层），绑定不上
# 真正属性 inkforge.security.key-file，故用 -D 直传，绕开歧义。
java -XX:MaxRAMPercentage=70 -XX:+UseContainerSupport \
  -Dinkforge.security.key-file="$KEY_FILE" \
  -jar /app/app.jar &
JAVA_PID=$!

echo "[entrypoint] 启动 Nginx（:80，反代 /api/ → :8080）..."
# nginx 前台运行，容器主进程；后端退出时脚本随之结束，平台自动重启容器。
trap 'kill $JAVA_PID 2>/dev/null || true' TERM INT
nginx -g 'daemon off;' &
NGINX_PID=$!

# 等待任一进程退出：后端崩了就结束容器，让平台拉起新容器（健康状态可见）
wait -n $JAVA_PID $NGINX_PID
STATUS=$?
kill $JAVA_PID $NGINX_PID 2>/dev/null || true
exit $STATUS
