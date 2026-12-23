# 墨坊 InkForge

> 一间由多个 AI Agent 协作、但把最终决定留给创作者的内容工作台。

墨坊从一个念头出发，陪伴创作者完成选题、大纲、初稿、试读、定稿与复盘。AI 提供候选和建议，创作者决定保留什么、修改什么以及何时定稿。

![创作书案](docs/screenshots/home.webp)

## 做了什么

- **完整创作流程**：选题、写作、审稿、改稿与复盘由不同 Agent 承担，每一步都可以暂停、回退或亲自改写。
- **个人风格库**：上传代表作后，通过向量检索把句式和用词偏好带入写作与审稿，而不是每次重新描述风格。
- **可执行的试读建议**：从篇幅、口语化、风格一致等维度汇总问题；单条规则失败不会阻断其余建议，采纳权始终属于创作者。
- **长期记忆与复盘**：保存写作偏好、改稿决策和发布数据，用看板回顾内容表现与模型调用成本。

| 选题与协作 | 试读与改稿 | 数据复盘 |
| :---: | :---: | :---: |
| ![选题](docs/screenshots/topics.webp) | ![试读](docs/screenshots/editor.webp) | ![复盘](docs/screenshots/dashboard.webp) |

## 技术架构

前端采用 Vue 3、TypeScript、Naive UI、Pinia 与 ECharts；后端采用 Java 17、Spring Boot 3、Spring AI、Spring Data JPA、Flyway 和 MySQL 8。前后端通过 HTTP/SSE 通信，Docker Compose 负责 MySQL、后端与前端的整体编排。

模型层支持 DeepSeek、智谱和通义运行时切换。Agent 执行链统一处理任务槽、重试、超时、备用 Provider 降级、结果缓存和用量记录；风格检索与长期记忆通过 Advisor 链进入写作和审稿过程。

## 关键设计取舍

**审稿规则不短路。** 创作者需要的是完整修改清单，而不是第一个错误，所以责任链会汇总全部规则结果。

**模型调用不放进数据库事务。** 大模型耗时不可控，长事务只会放大连接占用和失败恢复成本；项目把模型调用与短事务落库分开处理。

**替换实现时不动业务接口。** `MemoryPort`、`OrchestratorPort` 与 `InkVectorStore` 隔离具体实现，便于在配置切换或后续替换组件时复用同一套业务流程。

## 一次实测踩坑

MySQL `DATETIME` 与 Java `Instant` 的精度不同，曾导致乐观锁使用的时间基线始终无法相等。最后把写入与服务层的时间统一截断到秒，并补上回归验证。这个问题让我意识到，AI 应用的难点并不只在提示词和模型选择，时间精度、事务边界、密钥存储和失败降级同样决定系统能否真正运行。

## 快速启动

```bash
# 在仓库根目录创建 .env，并替换为自定义密码
cat > .env <<'EOF'
MYSQL_ROOT_PASSWORD=<root 密码>
INKFORGE_DB_PWD=<应用账号密码>
EOF

docker compose up -d --build
# 打开 http://localhost，在设置页配置模型 Provider
```

本地开发需要 JDK 17、Node 22 和 MySQL 8，详细步骤见 [开发指南](docs/development.md)。

## 验证与文档

仓库包含 77 项自动化测试及 M0—M6 验收记录。

- [架构与设计决策](docs/architecture.md)
- [开发与测试指南](docs/development.md)
- [人工验收清单](docs/acceptance-m5-manual.md)

当前版本不直接连接内容平台发布；定稿、数据录入和复盘都在应用内完成。
