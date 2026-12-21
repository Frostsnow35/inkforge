# 墨坊 InkForge

![Java](https://img.shields.io/badge/Java-17-orange) ![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5-brightgreen) ![Spring AI](https://img.shields.io/badge/Spring%20AI-1.0-blue) ![Vue](https://img.shields.io/badge/Vue-3-42b883) ![MySQL](https://img.shields.io/badge/MySQL-8-4479a1) ![Tests](https://img.shields.io/badge/tests-77%20passing-success)

> **AI 负责拓展表达的可能性，创作者负责决定表达的意义。**

墨坊不是一台"一键产出爆款"的代写机器，而是一间陪你写字的古风工坊。

把技术学习笔记交给它，它会学你的文风；你只写下此刻想说的一个念头，它替你铺开选题、拟定大纲、落笔起草、逐句试读、回看复盘——而"留哪句、改哪里、发不发"的每一个决定，始终握在你自己手里。发布后的数据回流，它再替你复盘沉淀，下一次更懂你的赛道与读者。

## 创作书案 · 灯火常明

夜晚的书桌上方悬着六盏灯笼，对应写作的六个阶段：**选题 · 大纲 · 初稿 · 试读 · 定稿 · 复盘**。走到哪一步，哪盏灯才亮起；尚未开始的阶段只是静静候场，不点亮、也不假装完成。

![创作书案](docs/screenshots/home.webp)

## 从一句念头，到一篇你自己的笔记

你说"想写雨后散步"。策划 **拾萤** 递上几个方向，由**你**挑一个最像自己的；执笔 **砚生** 顺着大纲落笔初稿；校阅 **青简** 逐句试读，只给建议、不动你的原话；最后的定稿与复盘，重新交回你手中。

![选题与协作](docs/screenshots/topics.webp)

![试读与改稿](docs/screenshots/editor.webp)

## 核心功能

- **创作书案**：一句话起笔，选题、大纲、初稿、试读、定稿、复盘一条龙；每一步都可暂停、回退、亲自改写，AI 的产物永远先交给你确认。
- **选题库**：输入赛道关键词与热点素材，生成目标人群、内容角度、差异化建议齐备的选题清单；选中一键采纳创建稿件，选题与稿件双向关联、进度全程可查。
- **试读建议，而非裁决**：青简从 emoji 密度、篇幅、标签合规、平台违禁词、技术事实、口语化程度、标题钩子强度、标签相关、风格一致九个维度给出可执行建议，采纳哪一条由你决定；定稿只保存作品，发不发也由你。
- **请执笔帮忙**：和改稿助手多轮对话——"把第二段改口语一点""结尾别升华"——按段落精准定位修改，候选稿确认前原文一字不动。
- **个人风格库**：上传代表作与学习笔记，AI 学习你的句式、语气与用词，写作与试读时自动带入，每篇都更像你亲手写的。
- **越用越懂你**：写作偏好、采纳决策、复盘结论持续沉淀为长期记忆，看得见、可追溯、可随时停用，写作与试读时自动注入。
- **数据复盘与看板**：录入发布后的阅读、点赞、收藏、评论、涨粉，自动对比历史均值、输出亮点与不足归因；效果趋势、选题表现排行与 Token 成本曲线可视化一目了然，有价值的结论一键沉淀为记忆。

## 页面速览

| 我的稿件 | 创作记忆 | 数据复盘 |
| :---: | :---: | :---: |
| ![我的稿件](docs/screenshots/manuscripts.webp) | ![创作记忆](docs/screenshots/memory.webp) | ![数据复盘](docs/screenshots/dashboard.webp) |

## 协作流程

```mermaid
flowchart LR
    P[拾萤 · 策划选题] --> O[拟定大纲]
    O --> W[砚生 · 执笔初稿]
    W --> E[青简 · 试读建议]
    E --> R{你 · 是否定稿}
    R -->|还想改| W
    R -->|定稿| F[定稿]
    F --> V[复盘 · 沉淀记忆]
    V -.->|越写越懂你| P
```

## 技术栈

Vue 3 · Naive UI · Pinia · ECharts ｜ Spring Boot 3 · Spring AI 1.0 · Spring Data JPA · Flyway · MySQL 8 · Docker Compose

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
- `.codeartsdoer/specs/inkforge/` — SDD 规范：需求（EARS）/ 设计 / 任务拆分 / 里程碑验收存档

## 里程碑

| 里程碑 | 任务 | 状态 | 验收存档 |
| --- | --- | --- | --- |
| M0 脚手架与基础设施 | 13 | ✅ | `acceptance-m0.md` |
| M1 最小闭环（稿件 + 三 Agent + 终审） | 15 | ✅ | `acceptance-m1.md` |
| M2 工具调用与选题策划 | 5 | ✅ | `acceptance-m2.md` |
| M3 风格库 RAG（MySQL 自研向量存储） | 6 | ✅ | `acceptance-m3.md` |
| M4 编排 + 记忆（MemoryPort/OrchestratorPort 双实现） | 9 | ✅ | `docs/acceptance-m5-manual.md` + 评测集 |
| M5 手写内核替换（评测集回归） | 5 | ✅ | `docs/acceptance-m5-manual.md` + 评测集 |
| M6 复盘与看板（发布数据/复盘/Dashboard/导入导出） | 7 | ✅ | `acceptance-m6.md` |

**55 个任务 · 77 个测试全绿 · 六份端到端验收存档**。