# 架构与设计决策

## 总体形态

前后端分离的单机应用：`inkforge-ui`（Vue 3 SPA）→ HTTP/SSE → `inkforge-server`（Spring Boot 3，Maven 单模块）→ MySQL 8。唯一外网依赖为 LLM Provider API。

## 请求链路（SSE 双通道）

| 通道 | 端点 | 客户端 | 用途 |
| --- | --- | --- | --- |
| 任务流 | `POST /api/agents/{type}/run`、`/editor/review` | fetch-event-source（POST） | STAGE/DELTA/REVIEW_ITEM/DONE/ERROR 逐帧推送 |
| 全局事件 | `GET /api/events` | 原生 EventSource（App 级唯一连接） | 业务事件广播（稿件状态、Agent 运行） |

帧格式约定：`event` 名承载类型，`data` 只发载荷 JSON；全局事件统一默认 message 帧、载荷内含 `type` 供前端分发。

## Agent 执行链

```
AgentFactory（按 taskType 装配 Definition）
        ↓
AbstractAgentExecutor（模板方法：RUN 创建 → 任务槽 → 快照 → 容错 → 产物 → 事件）
        ↓                            ↘ 钩子 beforeCall/afterCall（子类写稿件/版本）
FaultToleranceExecutor（重试 3 次 → 超时 60s → 备用 Provider 降级）
        ↓
ChatClientFactory.buildFor（每次运行装配，配置修改即时生效）
        ↓
Advisor 链（设计 6.1 顺序）：ResultCache → StyleRag → LongTermMemory → MemoryWindow → UsageRecording
```

**端口接缝（M5 手写内核的结构性保障）**：`MemoryPort` / `OrchestratorPort` / `InkVectorStore` —— 换实现不换接口。

## 六大设计模式落点

| 模式 | 落点 | 业务驱动 |
| --- | --- | --- |
| 策略 | `LlmProviderStrategy` 三实现 + `LlmProviderRegistry` | DeepSeek/智谱/通义运行时切换 |
| 责任链 | `ReviewRuleChain`（9 条 `ReviewRule`） | 审稿规则不短路全量聚合 |
| 状态 | `ManuscriptStateMachine`（转移表 + 守卫） | 稿件六态生命周期，流转单一入口 |
| 工厂 | `AgentFactory` / `ChatClientFactory` | 按任务类型装配 Agent 与模型链 |
| 观察者 | `InkForgeEvent` 基类监听 → SSE/操作日志/流水线记录 | 稿件状态事件四订阅方互不感知 |
| 模板方法 | `AbstractAgentExecutor` / `AbstractLlmRule` | 执行骨架与 LLM 规则骨架共享，子类只填钩子 |

## 关键取舍

1. **责任链不短路变体**：审稿结论需要全量报告（B-5），单条 FAIL 不中断——与经典短路链刻意区分。
2. **时间戳秒级截断**：`@PrePersist` 与服务层统一 `truncatedTo(SECONDS)`——MySQL DATETIME 精度与 Java Instant 纳秒的错位会让乐观锁基线永不相等（实测踩坑）。
3. **事务边界**：LLM 调用绝不进入 `@Transactional`（时长不可控）；DB 操作以短事务独立提交。测试中异步线程写库必须脱离 `@Transactional` 测试事务（看不到未提交 INSERT）。
4. **统一响应**：业务异常返回 HTTP 200 + 分段错误码（A 域 1xxx / B~G 域 2xxx / F 域 3xxx / 系统 4xxx）；乐观锁冲突是唯一 409；未捕获异常 500。
5. **表结构归 Flyway**：JPA `ddl-auto: validate` 只校验不建表；实体列名与 DDL 严格对齐（boolean `backup` ↔ 列 `is_backup` 需显式 `@Column`）。
6. **Key 安全**：API Key 仅以 AES-256-GCM 密文入库（主密钥 `~/.inkforge/secret.key`），响应只含尾号，日志零打印。