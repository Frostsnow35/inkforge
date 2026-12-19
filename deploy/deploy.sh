#!/usr/bin/env bash
# 墨坊 InkForge 服务器一键部署（任务 M6 交付延伸）
# 用法：在服务器上执行  bash deploy.sh <域名>
set -euo pipefail

REPO_URL="https://github.com/Frostsnow35/inkforge.git"
APP_DIR="$HOME/inkforge"

echo "==> 1/4 拉取代码"
if [ -d "$APP_DIR/.git" ]; then
  cd "$APP_DIR" && git pull --ff-only
else
  git clone --depth 1 "$REPO_URL" "$APP_DIR" && cd "$APP_DIR"
fi

echo "==> 2/4 准备 .env"
if [ ! -f deploy/.env ]; then
  cp deploy/.env.example deploy/.env
  echo "请编辑 deploy/.env 填写域名与密码后重新执行本脚本"
  exit 1
fi

echo "==> 3/4 检查 Docker"
if ! command -v docker >/dev/null; then
  curl -fsSL https://get.docker.com | sh   # 官方一键安装
fi

echo "==> 4/4 构建并启动（Caddy 自动签发 HTTPS 证书）"
DOMAIN_PLACEHOLDER=$(grep -oP 'DOMAIN=\K.*' deploy/.env | head -1)
echo "    域名：$DOMAIN_PLACEHOLDER（请确认 DNS A 记录已指向本机 $(curl -s ifconfig.me)）"
docker compose -f deploy/docker-compose.prod.yml --env-file deploy/.env up -d --build

echo "==> 部署完成，浏览器访问 https://$DOMAIN_PLACEHOLDER"