-- ============================================================
-- 墨坊 InkForge Flyway V1__init.sql
-- 依据：design.md 第 3.2 节（20 张表，任务 M0-3）
-- 约定：t_ 前缀；BIGINT 自增主键；不建物理外键（逻辑外键 + 普通索引）；
--       所有表带 created_at，多数带 updated_at；字符集继承库级 utf8mb4。
-- ============================================================

-- 1）t_manuscript —— 稿件（A-1~A-8）
CREATE TABLE t_manuscript (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  title         VARCHAR(64)  NOT NULL COMMENT '标题（≤20字为平台约束，入库不限严格长度）',
  content       LONGTEXT     NULL COMMENT '当前正文（自动保存直接更新此列，A-3 不产生版本）',
  tags          JSON         NULL COMMENT '标签数组 ["#Java", "#AI"]',
  status        VARCHAR(16)  NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/AI_REVIEWING/TO_REVISE/FINAL_REVIEW/PUBLISHED/RETROED',
  current_version_id BIGINT  NULL COMMENT '→ t_manuscript_version.id 当前版本指针',
  topic_id      BIGINT       NULL COMMENT '→ t_topic.id 关联选题（D-2 双向追溯）',
  style_enabled TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '风格增强开关（C-4）',
  deleted_at    DATETIME     NULL COMMENT '回收站：非空=已删除（A-8 软删除；30 天后 @Scheduled 物理清理）',
  content_updated_at DATETIME NULL COMMENT '最近内容变更时间（自动保存/乐观锁比对）',
  created_at    DATETIME NOT NULL,
  updated_at    DATETIME NOT NULL,
  KEY idx_status (status),
  KEY idx_topic (topic_id),
  KEY idx_deleted_updated (deleted_at, updated_at)
) COMMENT '稿件主表';

-- 2）t_manuscript_version —— 不可变版本（A-4/A-5/B-3/B-11）
CREATE TABLE t_manuscript_version (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  manuscript_id BIGINT NOT NULL COMMENT '→ t_manuscript.id',
  version_no    INT    NOT NULL COMMENT '稿件内递增序号',
  title         VARCHAR(64) NULL,
  content       LONGTEXT NOT NULL,
  tags          JSON NULL,
  source        VARCHAR(16) NOT NULL COMMENT 'AI_GENERATE / AGENT_REVISE / MANUAL / ROLLBACK',
  source_run_id BIGINT NULL COMMENT '→ t_agent_run.id（AI 生成/改稿溯源）',
  remark        VARCHAR(255) NULL COMMENT '回滚时记录"回滚自版本N"（A-5）',
  created_at    DATETIME NOT NULL,
  UNIQUE KEY uk_ms_ver (manuscript_id, version_no),
  KEY idx_source (manuscript_id, source)
) COMMENT '稿件不可变历史版本（仅插入，永不 UPDATE/DELETE）';

-- 3）t_status_log —— 状态流转记录（A-6/A-7）
CREATE TABLE t_status_log (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  manuscript_id BIGINT NOT NULL COMMENT '→ t_manuscript.id',
  from_status   VARCHAR(16) NULL,
  to_status     VARCHAR(16) NOT NULL,
  trigger_type  VARCHAR(16) NOT NULL COMMENT 'USER / AGENT / PIPELINE / SYSTEM',
  detail        VARCHAR(255) NULL COMMENT '如"审稿不通过：2 条规则不通过"',
  created_at    DATETIME NOT NULL,
  KEY idx_ms (manuscript_id, created_at)
) COMMENT '稿件状态流转记录';

-- 4）t_topic —— 选题库（D-1/D-2/B-8）
CREATE TABLE t_topic (
  id             BIGINT AUTO_INCREMENT PRIMARY KEY,
  name           VARCHAR(64) NOT NULL COMMENT '选题名称',
  target_audience VARCHAR(128) NULL COMMENT '目标人群',
  angle          VARCHAR(255) NULL COMMENT '内容角度',
  differentiation VARCHAR(255) NULL COMMENT '差异化建议',
  source         VARCHAR(16) NOT NULL COMMENT 'AGENT / MANUAL',
  source_run_id  BIGINT NULL COMMENT '→ t_agent_run.id（B-8 溯源）',
  status         VARCHAR(16) NOT NULL DEFAULT 'TODO' COMMENT 'TODO待写 / WRITEN已写 / ABANDONED放弃',
  adopted_manuscript_id BIGINT NULL COMMENT '→ t_manuscript.id（D-2 采纳后回填，双向追溯）',
  hot_topics_used TINYINT(1) DEFAULT 0 COMMENT '是否含实时热点（B-9 降级提示依据）',
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  KEY idx_status (status),
  KEY idx_adopted (adopted_manuscript_id)
) COMMENT '选题库';

-- 5）t_style_document —— 风格文档（C-1/C-3/C-6）
CREATE TABLE t_style_document (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  name        VARCHAR(128) NOT NULL,
  doc_type    VARCHAR(16) NOT NULL COMMENT 'REPRESENTATIVE代表作 / NOTE学习笔记 / DEVLOG开发日志（C-1）',
  raw_text    LONGTEXT NOT NULL COMMENT '原文（保留以便重新分块，C-3 重处理）',
  char_count  INT NOT NULL,
  chunk_count INT DEFAULT 0,
  status      VARCHAR(16) NOT NULL DEFAULT 'PROCESSING' COMMENT 'PROCESSING / DONE / FAILED（C-3）',
  fail_reason VARCHAR(255) NULL,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  KEY idx_type_status (doc_type, status)
) COMMENT '风格文档';

-- 6）t_style_chunk —— 分块 + 向量（C-2，拍板#1：MySQL 自研向量存储）
CREATE TABLE t_style_chunk (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  document_id   BIGINT NOT NULL COMMENT '→ t_style_document.id',
  seq_no        INT NOT NULL COMMENT '块序号（引用定位：文档名+序号，C-2）',
  content       TEXT NOT NULL,
  embedding     JSON NOT NULL COMMENT 'float[] 向量（JPA AttributeConverter 映射）',
  embedding_dim INT NOT NULL,
  embedding_provider VARCHAR(16) NOT NULL COMMENT '生成该向量的 Embedding 提供商',
  embedding_model    VARCHAR(64) NOT NULL,
  created_at DATETIME NOT NULL,
  UNIQUE KEY uk_doc_seq (document_id, seq_no),
  KEY idx_dim (document_id, embedding_dim)
) COMMENT '风格分块与向量（检索：应用层余弦相似度 Top-K）';

-- 7）t_publish_data —— 发布数据（D-3，拍板#10：预留小红书特有指标）
CREATE TABLE t_publish_data (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  manuscript_id BIGINT NOT NULL COMMENT '→ t_manuscript.id',
  published_at  DATETIME NOT NULL COMMENT '发布时间（D-3）',
  read_count    INT DEFAULT 0 COMMENT '阅读数',
  like_count    INT DEFAULT 0 COMMENT '点赞数',
  collect_count INT DEFAULT 0 COMMENT '收藏数',
  comment_count INT DEFAULT 0 COMMENT '评论数',
  follower_gain INT DEFAULT 0 COMMENT '涨粉数',
  search_exposure   INT NULL COMMENT '搜索曝光（拍板#10 预留）',
  homepage_visit    INT NULL COMMENT '主页访问（拍板#10 预留）',
  note_click_rate   DECIMAL(5,4) NULL COMMENT '点击率（拍板#10 预留）',
  share_count       INT NULL COMMENT '分享数（拍板#10 预留）',
  platform_extra    JSON NULL COMMENT '其他扩展指标兜底（D-8 多平台演进）',
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  UNIQUE KEY uk_ms (manuscript_id)
) COMMENT '发布数据';

-- 8）t_publish_data_log —— 修改痕迹（D-4）
CREATE TABLE t_publish_data_log (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  publish_data_id BIGINT NOT NULL COMMENT '→ t_publish_data.id',
  field_name      VARCHAR(32) NOT NULL COMMENT '变更字段，如 like_count',
  old_value       VARCHAR(32) NULL,
  new_value       VARCHAR(32) NOT NULL,
  changed_at      DATETIME NOT NULL,
  KEY idx_pd (publish_data_id, changed_at)
) COMMENT '发布数据修改痕迹';

-- 9）t_agent_session —— Agent 会话（E-1/E-3）
CREATE TABLE t_agent_session (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  manuscript_id BIGINT NULL COMMENT '→ t_manuscript.id（改稿会话绑定稿件，E-1；可空=非稿件会话）',
  session_type  VARCHAR(16) NOT NULL COMMENT 'REVISE改稿 / WRITER / EDITOR 等',
  title         VARCHAR(128) NULL,
  status        VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / CLOSED',
  created_at DATETIME NOT NULL,
  last_active_at DATETIME NOT NULL,
  KEY idx_ms (manuscript_id, session_type)
) COMMENT 'Agent 会话';

-- 10）t_agent_message —— 会话消息（E-3，拍板#9：自建表，M5 手写内核复用）
CREATE TABLE t_agent_message (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  session_id BIGINT NOT NULL COMMENT '→ t_agent_session.id',
  seq_no     INT NOT NULL COMMENT '会话内递增序号',
  role       VARCHAR(12) NOT NULL COMMENT 'USER / ASSISTANT / TOOL',
  content    LONGTEXT NOT NULL COMMENT '含候选稿 JSON（E-2）',
  meta       JSON NULL COMMENT '如改动段落号列表、确认状态',
  token_in INT NULL,
  token_out INT NULL,
  created_at DATETIME NOT NULL,
  UNIQUE KEY uk_sess_seq (session_id, seq_no)
) COMMENT '会话消息（短期窗口数据源）';

-- 11）t_long_term_memory —— 长期记忆（E-4~E-6/D-6，拍板#9）
CREATE TABLE t_long_term_memory (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  category   VARCHAR(16) NOT NULL COMMENT 'PREFERENCE写作偏好 / DECISION采纳驳回决策 / CONCLUSION复盘结论 / MANUAL手动偏好',
  content    TEXT NOT NULL COMMENT '一条独立记忆（一句话/一条结论）',
  source     VARCHAR(16) NOT NULL COMMENT 'AGENT（复盘沉淀D-6/决策监听器） / MANUAL（E-6）',
  source_ref VARCHAR(64) NULL COMMENT '来源引用（如 manuscript#12 复盘报告）',
  embedding  JSON NULL COMMENT '语义检索用（E-5），生成失败允许为空→退化为关键词匹配',
  weight     DECIMAL(3,2) DEFAULT 1.0 COMMENT '重要度（命中加权的可调参数）',
  hit_count  INT DEFAULT 0,
  last_used_at DATETIME NULL,
  enabled    TINYINT(1) DEFAULT 1 COMMENT '删除=逻辑停用（E-6 删除错误记忆）',
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  KEY idx_cat (category, enabled)
) COMMENT '长期记忆';

-- 12）t_llm_provider_config —— Provider 配置（F-1~F-3，NFR-7）
CREATE TABLE t_llm_provider_config (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  name          VARCHAR(32) NOT NULL COMMENT '展示名，如"DeepSeek主力"',
  provider_type VARCHAR(16) NOT NULL COMMENT 'DEEPSEEK / ZHIPU / DASHSCOPE（F-1）',
  base_url      VARCHAR(255) NOT NULL,
  api_key_cipher VARBINARY(512) NOT NULL COMMENT 'AES-256-GCM 密文（NFR-7，主密钥在 ~/.inkforge/secret.key）',
  api_key_tail  VARCHAR(8) NULL COMMENT 'Key 末 4 位，用于界面脱敏回显',
  models        JSON NOT NULL COMMENT '可用模型清单 ["deepseek-chat", ...]',
  is_backup     TINYINT(1) DEFAULT 0 COMMENT '备用 Provider 标记（F-6 降级目标）',
  last_test_ok  TINYINT(1) NULL COMMENT '最近连通性测试结果（F-2）',
  last_test_at  DATETIME NULL,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL
) COMMENT 'LLM Provider 配置（Key 加密入库，响应永不回显完整 Key）';

-- 13）t_model_config —— 模型分级映射（F-4）
CREATE TABLE t_model_config (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY,
  task_type    VARCHAR(16) NOT NULL COMMENT 'WRITER / EDITOR / PLANNER / RETRO / REVISE / EMBEDDING',
  provider_id  BIGINT NOT NULL DEFAULT 0 COMMENT '→ t_llm_provider_config.id（0=待配置占位，Provider 建立后回填）',
  model_name   VARCHAR(64) NOT NULL COMMENT '如写作=deepseek-chat(强)，审稿=glm-4-flash(轻)',
  temperature  DECIMAL(3,2) DEFAULT 0.70,
  max_tokens   INT DEFAULT 4096,
  updated_at   DATETIME NOT NULL,
  UNIQUE KEY uk_task (task_type)
) COMMENT '模型分级映射（种子为拍板默认值，UI 可改即时生效）';

-- 14）t_token_usage —— Token 用量（H-1/H-2/NFR-6）
CREATE TABLE t_token_usage (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  run_id        BIGINT NULL COMMENT '→ t_agent_run.id（可按篇聚合 → NFR-6 单篇成本）',
  manuscript_id BIGINT NULL COMMENT '冗余，便于按稿聚合',
  task_type     VARCHAR(16) NOT NULL,
  provider_id   BIGINT NULL,
  provider_name VARCHAR(32) NULL COMMENT '冗余名称，防 Provider 删除后无法统计',
  model         VARCHAR(64) NOT NULL,
  prompt_tokens INT NOT NULL,
  completion_tokens INT NOT NULL,
  cost_estimated DECIMAL(8,4) NULL COMMENT '按价格表估算的人民币成本（H-3 预算）',
  duration_ms   INT NOT NULL,
  call_status   VARCHAR(12) NOT NULL COMMENT 'SUCCESS / FAILED / DEGRADED / CACHED',
  created_at    DATETIME NOT NULL,
  KEY idx_time (created_at),
  KEY idx_task_time (task_type, created_at),
  KEY idx_ms (manuscript_id)
) COMMENT 'Token 用量记录';

-- 15）t_pipeline_run —— 流水线运行记录（G-3~G-5）
CREATE TABLE t_pipeline_run (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  manuscript_id BIGINT NULL COMMENT '→ t_manuscript.id（选题步骤阶段可为空，产物落地后回填）',
  pipeline_type VARCHAR(16) NOT NULL COMMENT 'FULL完整流水线 / SINGLE单Agent（单Agent运行不建 run）',
  status        VARCHAR(16) NOT NULL COMMENT 'RUNNING / DONE / INTERRUPTED / FAILED',
  current_step  INT DEFAULT 0,
  interrupted_reason VARCHAR(255) NULL,
  started_at DATETIME NOT NULL,
  finished_at DATETIME NULL,
  KEY idx_status (status),
  KEY idx_ms (manuscript_id)
) COMMENT '流水线运行记录';

-- 16）t_pipeline_step —— 流水线步骤（G-3~G-4）
CREATE TABLE t_pipeline_step (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  run_id      BIGINT NOT NULL COMMENT '→ t_pipeline_run.id',
  step_order  INT NOT NULL COMMENT '1=选题策划 2=写手 3=编辑部审稿（G-3 顺序）',
  step_type   VARCHAR(16) NOT NULL COMMENT 'PLANNER / WRITER / EDITOR',
  status      VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / RUNNING / DONE / SKIPPED / FAILED / INTERRUPTED',
  agent_run_id BIGINT NULL COMMENT '→ t_agent_run.id（产物复用的句柄，G-4 恢复不重复调用）',
  started_at DATETIME NULL,
  finished_at DATETIME NULL,
  duration_ms INT NULL,
  UNIQUE KEY uk_run_step (run_id, step_order)
) COMMENT '流水线步骤';

-- 17）t_agent_run —— Agent 运行记录（G-2/F-6/H-6/NFR-8）
CREATE TABLE t_agent_run (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  session_id    BIGINT NULL COMMENT '→ t_agent_session.id',
  manuscript_id BIGINT NULL,
  task_type     VARCHAR(16) NOT NULL COMMENT 'WRITER / EDITOR / PLANNER / RETRO / REVISE',
  status        VARCHAR(16) NOT NULL COMMENT 'RUNNING / DONE / FAILED / TIMEOUT / CANCELLED',
  input_digest  CHAR(64) NULL COMMENT '缓存键 SHA-256（H-4）',
  instruction   TEXT NULL COMMENT '写作指令快照（B-2）',
  provider_id   BIGINT NULL,
  model VARCHAR(64) NULL,
  degraded_from_provider VARCHAR(32) NULL COMMENT '降级标注：主 Provider 名（F-6）',
  retry_count   INT DEFAULT 0,
  error_msg     TEXT NULL,
  started_at DATETIME NOT NULL,
  finished_at DATETIME NULL,
  KEY idx_ms_time (manuscript_id, started_at),
  KEY idx_digest (input_digest),
  KEY idx_status_time (status, started_at)
) COMMENT 'Agent 运行记录';

-- 18）t_agent_artifact —— 中间产物（G-2/B-10/D-5）
CREATE TABLE t_agent_artifact (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  run_id        BIGINT NOT NULL COMMENT '→ t_agent_run.id',
  artifact_type VARCHAR(24) NOT NULL COMMENT 'INSTRUCTION / GENERATION / REVIEW_REPORT / TOOL_RESULT / RETRO_REPORT',
  content       LONGTEXT NOT NULL COMMENT 'JSON 或纯文本',
  created_at    DATETIME NOT NULL,
  KEY idx_run (run_id, artifact_type)
) COMMENT 'Agent 中间产物';

-- 19）t_result_cache —— 结果缓存（H-4）
CREATE TABLE t_result_cache (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  cache_key   CHAR(64) NOT NULL COMMENT 'SHA-256(providerId+model+taskType+最终prompt摘要+提示词版本号)',
  provider_id BIGINT NULL,
  model VARCHAR(64) NULL,
  task_type VARCHAR(16) NULL,
  response    LONGTEXT NOT NULL,
  token_saved INT DEFAULT 0 COMMENT '命中时节省的 Token（H-4 不产生新消耗）',
  hit_count   INT DEFAULT 0,
  created_at  DATETIME NOT NULL,
  expires_at  DATETIME NOT NULL,
  UNIQUE KEY uk_key (cache_key),
  KEY idx_expire (expires_at)
) COMMENT '结果缓存（键=RAG/记忆注入后的最终 prompt 摘要）';

-- 20）t_app_config —— 运行时 KV 配置（H-3/A-3）
CREATE TABLE t_app_config (
  cfg_key   VARCHAR(48) PRIMARY KEY,
  cfg_value VARCHAR(255) NOT NULL,
  updated_at DATETIME NOT NULL
) COMMENT '运行时 KV 配置（预算等）';

-- ============================================================
-- 种子数据（任务 M0-3）
-- ============================================================

-- 模型分级种子（拍板默认值；provider_id=0 为占位，Provider 配置后经 UI/接口回填）
INSERT INTO t_model_config (task_type, provider_id, model_name, temperature, max_tokens, updated_at) VALUES
  ('WRITER',    0, 'deepseek-chat', 0.70, 4096, NOW()),
  ('EDITOR',    0, 'glm-4-flash',   0.30, 2048, NOW()),
  ('PLANNER',   0, 'deepseek-chat', 0.80, 4096, NOW()),
  ('RETRO',     0, 'deepseek-chat', 0.50, 4096, NOW()),
  ('REVISE',    0, 'deepseek-chat', 0.70, 4096, NOW()),
  ('EMBEDDING', 0, 'embedding-3',   0.00,    0, NOW());

-- 运行时 KV 配置种子（H-3 预算 / A-3 自动保存间隔）
INSERT INTO t_app_config (cfg_key, cfg_value, updated_at) VALUES
  ('budget.monthly_limit_yuan', '50',   NOW()),
  ('budget.warn_percent_1',     '80',   NOW()),
  ('budget.warn_percent_2',     '100',  NOW()),
  ('auto_save_interval_ms',     '2000', NOW());