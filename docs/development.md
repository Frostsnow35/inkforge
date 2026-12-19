# 开发指南

## 环境与启动

- JDK 17 / Node 22 / MySQL 8（本机 `C:\Program Files\MySQL\MySQL Server 8.0`）
- 后端启动：`INKFORGE_DB_PWD='<密码>' mvn spring-boot:run`（密码经环境变量注入，任何文件不含密码）
- 前端启动：`npm run dev`（dev 端口 3100——5173 起的端口段被 Windows 保留会 EACCES）
- 首启生成 AES 主密钥 `~/.inkforge/secret.key`

## 测试体系

- `mvn test`：集成测试用真实 MySQL（`@SpringBootTest` + `@Transactional` 回滚，key-file 经 properties 指向项目内路径）
- **相对断言**：列表/计数类断言以运行时基线为准（单机开发库存在历史数据，精确 total 会误报）
- **异步写库场景禁用 @Transactional**：流式/容错路径的 DB 写在独立线程独立事务，测试事务看不到未提交数据——改用真实提交 + `@AfterEach` 清理
- 失败模拟零延迟手段：档位 `providerId` 指向不存在的 Provider（本地查询即抛）；避免坏 URL（DNS/连接栈等待不可控）
- 并发原语测试注意许可归还：`Semaphore` 泄漏会污染同 JVM 后续测试

## 验收流程规范

每个里程碑收尾执行端到端走查并将记录存档至 `specs/inkforge/acceptance-m{X}.md`：
逐项打勾 + 证据（数值/响应片段）+ 过程中发现的问题与修复。走查脚本用 Python 直调 HTTP（JSON 响应必须 UTF-8 编码发送——curl 中文在本机 shell 会以 GBK 发出导致服务端解析失败）。

## 已知坑清单（每条都真实踩过）

1. **`mvn spring-boot:run` 不触发 process-resources**——改 yml 后必须先 `mvn compile`。
2. **Spring Boot 3.x 插件参数改名**：`jvmArguments` → `jvmParameters`。
3. **exclude 双入口**：`@SpringBootApplication(exclude=...)` 注解与 `spring.autoconfigure.exclude` 合并生效，清一处漏另一处会"启动成功但功能静默缺失"。
4. **logback 自定义转换器**：`MessageConverter` 无 `transform` 方法；`CompositeConverter` 是泛型类；括号复合语法 `%mask(%msg)` 在本版本组合下引发 `%n` 字面化与占位符退化——**放弃自定义转换器，防线前移至代码层**。
5. **SLF4J 占位符与参数数量必须一致**：错位时日志数值全错（测试日志当场抓出）。
6. **AgentController 类似子类 Bean 歧义**：抽象基类与其子类同为 `@Component` 时按类型注入需 `@Primary`。
7. **纯 `new` 配置类字段默认值**：嵌套 Range 默认 0/0（合法值只在 yml 绑定时出现）——代码级默认必须与 yml 种子一致。
8. **智谱对未知 model 名容错路由**：改模型名无法稳定模拟 LLM 失败；用不存在的 providerId（本地查询即抛）。
9. **Windows 上坏地址（DNS/loopback 拒绝端口）的连接等待很长**：容错/失败模拟一律用零延迟手段。
10. **Spring AI API 以 javap 探本地 jar 为准**：`EmbeddingResponse.getResults()`、`ChatClientResponse.chatResponse()` 等与文档记忆有偏差。
11. **`List<Object>` 构造注入会拉进全容器 Bean**：Spring 对 `List<Object>` 候选解析包含所有 Bean（ChatClientBuilder 等），导致依赖链爆炸启动失败——工具注册表等"对象集合"场景必须显式注入具体类型。
12. **`@Tool` 工具方法返回 record**：Spring AI 工具返回值经 resultConverter 序列化，record 可直接返回；工具内不抛异常，降级语义内聚在返回值（available=false + reason）。

## 里程碑验收清单模板

- 逐项打勾 + 证据（数值/响应片段）
- 过程中发现的问题与修复单独成节
- 全局终态检查：无 RUNNING 残留、无排队、配置完好