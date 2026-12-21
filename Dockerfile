# 墨坊 InkForge — 微信云托管单容器构建
# 构建上下文：项目根目录 E:/SolidBlade
# 对外端口：80（微信云托管控制台端口填 80）
# 内部：Nginx:80 反代 /api/ → Spring Boot:8080

# ===== Stage 1: Vue 前端构建 =====
FROM node:22-alpine AS web-build
WORKDIR /web
COPY inkforge-ui/package.json inkforge-ui/package-lock.json ./
RUN npm ci --registry=https://registry.npmmirror.com
COPY inkforge-ui/ .
RUN npm run build

# ===== Stage 2: Spring Boot 后端构建 =====
FROM maven:3.9-eclipse-temurin-17 AS server-build
WORKDIR /server
COPY deploy/wechat/settings.xml /root/.m2/settings.xml
COPY inkforge-server/pom.xml .
RUN mvn -q -B dependency:go-offline
COPY inkforge-server/src ./src
RUN mvn -q -B package -DskipTests

# ===== Stage 3: 运行镜像 =====
FROM eclipse-temurin:17-jre
WORKDIR /app

# 国内 apt 源，装 nginx + curl（健康检查用）
RUN sed -i.bak \
      -e 's|http://archive.ubuntu.com/ubuntu|https://mirrors.tencent.com/ubuntu|g' \
      -e 's|http://security.ubuntu.com/ubuntu|https://mirrors.tencent.com/ubuntu|g' \
      /etc/apt/sources.list 2>/dev/null || true \
 && apt-get update \
 && apt-get install -y --no-install-recommends nginx curl \
 && rm -rf /var/lib/apt/lists/* \
 && rm -f /etc/nginx/sites-enabled/default /etc/nginx/conf.d/default.conf

COPY --from=web-build /web/dist /usr/share/nginx/html
COPY --from=server-build /server/target/*.jar /app/app.jar
COPY deploy/wechat/nginx.conf /etc/nginx/conf.d/inkforge.conf
COPY deploy/wechat/entrypoint.sh /app/entrypoint.sh
RUN chmod +x /app/entrypoint.sh

# AES 主密钥由 entrypoint.sh 从 INKFORGE_MASTER_KEY 写入 /app/data/secret.key，
# 并用 -Dinkforge.security.key-file 显式传给 JVM（不靠环境变量名映射）

EXPOSE 80

HEALTHCHECK --interval=30s --timeout=5s --start-period=90s --retries=3 \
  CMD curl -sf http://127.0.0.1/api/health || exit 1

ENTRYPOINT ["/app/entrypoint.sh"]
