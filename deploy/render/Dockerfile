# 墨坊 InkForge — Render 单容器镜像（前端 + 后端，外部 MySQL）
# 构建上下文：仓库根目录；对外端口：由 Render 注入的 $PORT（默认 10000）
# 数据库通过 SPRING_DATASOURCE_* 环境变量指向外部 MySQL（如 TiDB Cloud）。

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

# ===== Stage 3: 运行镜像（Nginx + Spring Boot）=====
FROM eclipse-temurin:17-jre
WORKDIR /app
ENV DEBIAN_FRONTEND=noninteractive

RUN apt-get update \
 && apt-get install -y --no-install-recommends nginx curl ca-certificates \
 && rm -rf /var/lib/apt/lists/* \
 && rm -f /etc/nginx/sites-enabled/default /etc/nginx/conf.d/default.conf

COPY --from=web-build /web/dist /usr/share/nginx/html
COPY --from=server-build /server/target/*.jar /app/app.jar
COPY deploy/render/nginx.conf /etc/nginx/conf.d/inkforge.conf
COPY deploy/render/entrypoint.sh /app/entrypoint.sh
RUN sed -i 's/\r$//' /app/entrypoint.sh \
 && chmod +x /app/entrypoint.sh \
 && mkdir -p /app/data

EXPOSE 10000

ENTRYPOINT ["/app/entrypoint.sh"]