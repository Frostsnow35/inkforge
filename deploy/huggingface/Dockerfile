# 墨坊 InkForge — Hugging Face Spaces 单容器镜像（内嵌 MySQL）
# 构建上下文：仓库根目录
#   docker build -f deploy/huggingface/Dockerfile -t inkforge-hf .
# 对外端口：7860（HF Docker Space 默认端口）
# 注：本镜像在 Hugging Face（海外）构建，故使用 npm / Maven 官方源，不用国内镜像。

# ===== Stage 1: Vue 前端构建 =====
FROM node:22-alpine AS web-build
WORKDIR /web
COPY inkforge-ui/package.json inkforge-ui/package-lock.json ./
RUN npm ci
COPY inkforge-ui/ .
RUN npm run build

# ===== Stage 2: Spring Boot 后端构建 =====
FROM maven:3.9-eclipse-temurin-17 AS server-build
WORKDIR /server
COPY inkforge-server/pom.xml .
RUN mvn -q -B dependency:go-offline
COPY inkforge-server/src ./src
RUN mvn -q -B package -DskipTests

# ===== Stage 3: 运行镜像（Nginx + Spring Boot + 内嵌 MySQL）=====
FROM eclipse-temurin:17-jre
WORKDIR /app
ENV DEBIAN_FRONTEND=noninteractive

# 安装 nginx 与 mysql-server；用 policy-rc.d 阻止安装期自动启动 mysqld
RUN printf '#!/bin/sh\nexit 101\n' > /usr/sbin/policy-rc.d && chmod +x /usr/sbin/policy-rc.d \
 && apt-get update \
 && apt-get install -y --no-install-recommends nginx mysql-server mysql-client curl bash ca-certificates \
 && rm -rf /var/lib/apt/lists/* \
 && rm -f /usr/sbin/policy-rc.d \
 && rm -f /etc/nginx/sites-enabled/default /etc/nginx/conf.d/default.conf

COPY --from=web-build /web/dist /usr/share/nginx/html
COPY --from=server-build /server/target/*.jar /app/app.jar
COPY deploy/huggingface/nginx.conf /etc/nginx/conf.d/inkforge.conf
COPY deploy/huggingface/entrypoint.sh /app/entrypoint.sh
RUN sed -i 's/\r$//' /app/entrypoint.sh \
 && chmod +x /app/entrypoint.sh \
 && mkdir -p /app/data /var/run/mysqld

EXPOSE 7860

ENTRYPOINT ["/app/entrypoint.sh"]