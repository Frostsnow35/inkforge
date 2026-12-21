#!/usr/bin/env bash
# 微信云托管部署前置：生成 AES 主密钥 + 打包上传 zip
# 用法（在 Windows Git Bash 中，项目根目录执行）：
#   bash deploy/wechat/prepare.sh
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

echo "==> 1/3 生成 AES-256 主密钥（Base64，32 字节）"
if command -v openssl >/dev/null 2>&1; then
  KEY="$(openssl rand -base64 32)"
else
  KEY="$(head -c 32 /dev/urandom | base64 | tr -d '\n')"
fi
echo "$KEY" > deploy/wechat/.master-key.local
echo "    密钥已写入 deploy/wechat/.master-key.local（此文件已在 .gitignore，不要提交/外发）"
echo "    将文件内容填入微信云托管控制台环境变量 INKFORGE_MASTER_KEY"

echo "==> 2/3 打包上传包（排除 node_modules / target / .git / 本地密钥）"
ZIP="inkforge-wxcloud-upload.zip"
rm -f "$ZIP"
if command -v zip >/dev/null 2>&1; then
  zip -qr "$ZIP" . \
    -x '*/node_modules/*' '*/target/*' '*/.git/*' \
       'deploy/.env' 'deploy/wechat/.master-key.local' \
       '*.zip' '.workbuddy/*'
else
  echo "    本机无 zip 命令，请安装后重试，或手动打包（手动打包务必排除 node_modules 与 target）"
  exit 1
fi

echo "==> 3/3 完成"
echo "    上传包：$ROOT/$ZIP"
echo "    下一步：微信云托管控制台 → 新建服务 → 上传该 zip → 端口填 80 → 配置环境变量 → 发布"
echo "    环境变量 MYSQL_* 三项从控制台 MySQL 页复制，切勿填到这里。"
