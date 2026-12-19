# 墨坊 InkForge

![Java](https://img.shields.io/badge/Java-17-orange) ![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5-brightgreen) ![Spring AI](https://img.shields.io/badge/Spring%20AI-1.0-blue) ![Vue](https://img.shields.io/badge/Vue-3-42b883) ![MySQL](https://img.shields.io/badge/MySQL-8-4479a1) ![Tests](https://img.shields.io/badge/tests-77%20passing-success)

**面向小红书技术内容创作者的多 Agent 内容流水线工作室**：选题策划 → 写手 → 编辑部审稿 → 改稿 → 终审 → 发布 → 复盘，叠加个人风格库与账号数据记忆，越用越懂你的赛道。

## 流水线一览

```mermaid
flowchart LR
    T[选题策划 Agent] -->|选题清单| W[写手 Agent]
    W -->|初稿| E[编辑部 Agent]
    E -->|审稿报告| R{人工终审}
    R -->|确认| P[发布]
    R -->|驳回| V[改稿 Agent]
    V --> E
    P --> S[复盘 Agent]
    S -.->|结论沉淀| T
```

五个 Agent 各司其职：**选题策划**生成四要素选题清单；**写手**按个人风格库注入产出带 emoji 的小红书体；**编辑部**跑 9 条审稿规则链（4 确定性 + 4 LLM + 条件规则）；**改稿**按审稿建议逐条修订；**复盘**输出四段固定结构报告并沉淀可复用结论。

## 核心特性

- **多 Agent 流水线**：写手（自检重试）、编辑部（9 条审稿规则链）、改稿（报告驱动）、选题策划，执行骨架与容错横切逻辑共享
- **模型分级与多 Provider**：写作/审稿/向量化分档配置，DeepSeek / 智谱 / 通义运行时切换（API Key AES-256-GCM 加密入库）
- **风格库 RAG**：笔记上传 → 分块 → 智谱 embedding-3 向量化 → MySQL 自研余弦检索（2048 维）→ 写作与审稿双路注入
- **记忆系统双实现**：`MemoryPort` 端口抽象 + Default / Handwritten 双内核，`inkforge.memory.kernel` 一键切换（M5 手写内核回归验证）
- **流水线编排双实现**：`OrchestratorPort` 端口抽象 + 中断恢复语义（跳过 DONE 步骤，零重复 Token）
- **容错与降级**：指数退避重试、调用超时、备用 Provider 自动降级并标注、任务槽排队可见
- **用量账本**：每次调用 token/耗时/成本落库，月度预算双档警戒横幅
- **版本与回收站**：不可变版本历史 + 乐观锁自动保存 + 30 天回收站自动清理
- **Dashboard**：发布效果趋势 / 选题表现排行 / Token 成本趋势（ECharts）

## 技术栈

| 层 | 选型 |
| --- | --- |
| 前端 | Vue 3 · Naive UI · Pinia · SSE 双通道（fetch-event-source） · ECharts |
| 后端 | Spring Boot 3 · Spring AI 1.0（ChatClient/Advisor/Tool Calling） |
| 数据 | MySQL 8 · Spring Data JPA · Flyway |
| Agent | 策略模式多 Provider · 责任链审稿 · 模板方法执行骨架 · 端口接缝（MemoryPort / OrchestratorPort / InkVectorStore） |

## 快速启动

环境要求：JDK 17 · Node 22 · MySQL 8

```bash
# 1. 数据库初始化（root 执行；应用密码在脚本内替换）
mysql -u root -p < inkforge-server/infra/init-database.sql

# 2. 后端（密码经环境变量注入）
cd inkforge-server
export INKFORGE_DB_PWD='<应用账号密码>'
mvn spring-boot:run

# 3. 前端
cd inkforge-ui
npm install && npm run dev

# 4. 打开 http://127.0.0.1:3100 → 设置页配置 Provider（粘贴 API Key，加密入库）
```

## 里程碑

| 里程碑 | 任务 | 状态 | 验收存档 |
| --- | --- | --- | --- |
| M0 脚手架与基础设施 | 13 | ✅ | `specs/inkforge/acceptance-m0.md` |
| M1 最小闭环（稿件 + 三 Agent + 终审） | 15 | ✅ | `specs/inkforge/acceptance-m1.md` |
| M2 工具调用与选题策划 | 5 | ✅ | `specs/inkforge/acceptance-m2.md` |
| M3 风格库 RAG（MySQL 自研向量存储） | 6 | ✅ | `specs/inkforge/acceptance-m3.md` |
| M4 编排 + 记忆（MemoryPort/OrchestratorPort 双实现） | 9 | ✅ | `docs/acceptance-m5-manual.md` + 评测集 |
| M5 手写内核替换（评测集回归） | 5 | ✅ | `docs/acceptance-m5-manual.md` + 评测集 |
| M6 复盘与看板（发布数据/复盘/Dashboard/导入导出） | 7 | ✅ | `specs/inkforge/acceptance-m6.md` |

**55 个任务 · 77 个测试全绿 · 六份端到端验收存档**。

## 部署（Docker Compose 一键启动）

```bash
# 1. 准备 .env（与 docker-compose.yml 同目录）
cat > .env <<'EOF'
MYSQL_ROOT_PASSWORD=<自定义 root 密码>
INKFORGE_DB_PWD=<自定义应用密码>
EOF

# 2. 构建并启动（MySQL + 后端 + 前端三容器，首次自动建表）
docker compose up -d --build

# 3. 打开 http://localhost → 设置页配置 Provider
```

> 数据持久化：MySQL 数据卷 `mysql-data`、AES 主密钥卷 `inkforge-data`；SSE 已在 Nginx 层关闭缓冲。

## 文档

- [docs/architecture.md](docs/architecture.md) — 架构与设计决策（六大设计模式落点、Agent 执行链、端口接缝）
- [docs/development.md](docs/development.md) — 开发指南（测试体系、验收流程规范、已知坑清单）
- `specs/inkforge/` — SDD 规范：需求（EARS）/ 设计 / 任务拆分 / 里程碑验收存档