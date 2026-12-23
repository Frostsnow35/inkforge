# 墨坊 InkForge

> 多 Agent 协作的内容创作工作台：AI 出候选稿，创作者决定定稿。

![创作书案](docs/screenshots/home.webp)

## 做了什么

覆盖选题、大纲、初稿、试读、定稿与复盘 6 个阶段；5 类 Agent 分工协作，每一步可暂停、回退或亲自改写。上传代表作后通过向量检索带入个人风格与长期偏好；审稿从篇幅、口语化、风格一致等维度汇总完整修改清单。

## 技术栈

Vue 3 + TypeScript + Naive UI + Pinia + ECharts；Java 17 + Spring Boot 3 + Spring AI + Spring Data JPA + Flyway + MySQL 8；HTTP/SSE、Docker Compose。支持 DeepSeek、智谱、通义运行时切换。

## 设计取舍

- **审稿不短路**：责任链汇总全部规则结果，不因单条失败中断。
- **模型调用不进数据库长事务**：避免长耗时占用连接，失败后保留可恢复状态。
- **端口隔离**：`MemoryPort`、`OrchestratorPort`、`InkVectorStore` 隔离实现，切换模型或存储时不动业务流程。
- **时间精度**：MySQL `DATETIME` 与 Java `Instant` 精度不同曾导致乐观锁时间基线不等，统一截断到秒后解决。

## 快速启动

```bash
cat > .env <<'EOF'
MYSQL_ROOT_PASSWORD=<root 密码>
INKFORGE_DB_PWD=<应用账号密码>
EOF

docker compose up -d --build
# 打开 http://localhost，在设置页配置模型 Provider
```

本地开发需 JDK 17、Node 22、MySQL 8。

## 文档

- [架构与设计决策](docs/architecture.md)
- [开发与测试指南](docs/development.md)
- [人工验收清单](docs/acceptance-m5-manual.md)
