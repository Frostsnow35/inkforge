# 墨坊 InkForge

![Java](https://img.shields.io/badge/Java-17-orange) ![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5-brightgreen) ![Spring AI](https://img.shields.io/badge/Spring%20AI-1.0-blue) ![Vue](https://img.shields.io/badge/Vue-3-42b883) ![MySQL](https://img.shields.io/badge/MySQL-8-4479a1) ![Tests](https://img.shields.io/badge/tests-77%20passing-success)

**一个帮你把技术学习笔记变成小红书爆款笔记的 AI 写作工作室。**

上传你的笔记让 AI 学会你的文风，输入一个关键词，收获一篇选题、成稿、配好标签、可以直接发布的小红书笔记。发布后的阅读、点赞、收藏数据回流给 AI，持续优化下一篇文章。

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

## 核心功能

### ✍️ AI 写稿

输入一句话选题指令，写手 Agent 自动产出标题、正文与标签齐备的小红书笔记：emoji 密度、口语化表达、钩子开头到互动引导的小红书体裁全部到位。生成后自动解析自检，产出直接写入稿件并保存为版本。

### 🔍 AI 审稿

编辑部 Agent 从九个维度审稿：emoji 密度、篇幅、标签合规、平台违禁词、技术事实性、口语化程度、标题钩子强度、标签相关性、风格一致性。每条结论都附原文位置与具体修改建议，一眼知道改哪里。

### 💬 对话式改稿

和改稿 Agent 多轮对话：「把第二段改口语一点」「这句太书面了」——AI 按段落精准定位修改，候选稿确认前稿件内容不变，确认后自动保存为新版本。

### 📚 选题库

输入赛道关键词与热点素材，生成目标人群、内容角度、差异化建议齐备的选题清单。选中的选题一键采纳创建稿件，选题与稿件双向关联、进度全程可查。

### 🎨 个人风格库

上传你的代表作与学习笔记，AI 学习你的句式、语气与用词习惯，写作与审稿时自动注入个人风格——每篇笔记都像你亲手写的。

### 📊 发布数据与复盘

录入发布后的阅读、点赞、收藏、评论、涨粉数据，复盘 Agent 自动对比历史均值，输出表现概览、亮点归因、不足归因与下次建议。有价值的结论一键沉淀为写作记忆，越写越懂你的赛道。

### 📈 数据看板

发布效果趋势、选题表现排行、Token 成本曲线，ECharts 可视化一目了然。

### 🧠 越用越懂你

写作偏好、采纳决策、复盘结论持续沉淀为长期记忆，写作与审稿时自动注入——用的越久，AI 越懂你的赛道和读者。

## 技术栈

Vue 3
Naive UI
Pinia
ECharts
Spring Boot 3
Spring AI 1.0
Spring Data JPA
Flyway
MySQL 8
Docker Compose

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
- [docs/development.md](docs/development.md) — 开发指南（测试体系、验收流程规范、经验清单）
- [docs/acceptance-m5-manual.md](docs/acceptance-m5-manual.md) — 双内核切换人工验收清单
- `specs/inkforge/` — SDD 规范：需求（EARS）/ 设计 / 任务拆分 / 里程碑验收存档