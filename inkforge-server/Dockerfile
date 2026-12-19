# ---- 构建阶段：Maven 打包 ----
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q dependency:go-offline
COPY src ./src
RUN mvn -q package -DskipTests

# ---- 运行阶段：JRE 精简镜像 ----
FROM eclipse-temurin:17-jre
WORKDIR /app

# AES 主密钥持久化目录（卷挂载，容器重建不丢失）
ENV INKFORGE_SECURITY_KEY_FILE=/app/data/secret.key
VOLUME /app/data

COPY --from=build /app/target/*.jar app.jar

EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=40s --retries=5 \
  CMD curl -sf http://localhost:8080/api/health || exit 1

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]