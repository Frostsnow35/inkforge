package com.inkforge.agent.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.inkforge.agent.core.FaultToleranceExecutor.CallTask;
import com.inkforge.agent.core.FaultToleranceExecutor.ExecutionResult;
import com.inkforge.agent.entity.AgentArtifact;
import com.inkforge.agent.entity.AgentRun;
import com.inkforge.agent.repository.AgentArtifactRepository;
import com.inkforge.agent.repository.AgentRunRepository;
import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.config.InkForgeProperties;
import com.inkforge.event.AgentRunEvent;
import com.inkforge.llm.client.ChatClientFactory;
import com.inkforge.llm.provider.ProviderManager;
import com.inkforge.llm.provider.entity.LlmProviderConfig;
import com.inkforge.llm.provider.entity.ModelConfig;
import com.inkforge.llm.provider.repository.LlmProviderConfigRepository;
import com.inkforge.llm.provider.repository.ModelConfigRepository;
import com.inkforge.manuscript.entity.Manuscript;
import com.inkforge.manuscript.entity.StatusLog;
import com.inkforge.manuscript.repository.ManuscriptRepository;
import com.inkforge.manuscript.repository.StatusLogRepository;
import com.inkforge.manuscript.state.ManuscriptStatus;
import com.inkforge.manuscript.state.TransitionTrigger;
import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

/**
 * AbstractAgentExecutor（任务 M1-6；模板方法落点）：五个 Agent 共享执行骨架——
 * 装配上下文 → 任务槽 → 快照 → 容错调用 → 产物/运行记录落库 → 事件发布；
 * 容错（重试/超时/降级）委托 {@link FaultToleranceExecutor}，用量由 Advisor 链记录。
 *
 * <p>钩子 beforeCall/afterCall（M1-8 起 WriterAgentExecutor 等子类覆盖写稿件/版本/事件）；
 * 骨架阶段本类直接实例化（默认钩子为空），通用路径即可用于验收。
 * 失败终态（H-6）：任务 FAILED + 稿件回发起前状态/内容快照，不残留半成品。
 */
@Slf4j
@Component
@Primary
@RequiredArgsConstructor
public class AbstractAgentExecutor {

    private final AgentTaskQueue taskQueue;
    private final ChatClientFactory chatClientFactory;
    private final ProviderManager providerManager;
    private final ModelConfigRepository modelConfigRepository;
    private final LlmProviderConfigRepository providerRepository;
    private final AgentRunRepository runRepository;
    private final AgentArtifactRepository artifactRepository;
    private final AgentFactory agentFactory;
    private final ManuscriptRepository manuscriptRepository;
    private final StatusLogRepository statusLogRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final InkForgeProperties properties;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private FaultToleranceExecutor faultTolerance;

    /** M4-1/M4-2：会话窗口与长期记忆注入（字段注入避免三个子类构造签名变更） */
    @Autowired
    private com.inkforge.memory.MemoryPort memoryPort;

    @Autowired
    private com.inkforge.memory.longterm.LongTermMemoryService longTermMemoryService;

    /** M4-8：预算阈值检查（不阻断，仅发布事件） */
    @Autowired
    private com.inkforge.llm.usage.BudgetService budgetService;

    @PostConstruct
    void initFaultTolerance() {
        faultTolerance = new FaultToleranceExecutor(properties);
    }

    /** 执行请求：任务类型 + 写作指令 + 绑定稿件（可空） */
    public record AgentRunRequest(String taskType, String instruction, Long manuscriptId) {
    }

    /** 稿件快照（H-6：失败恢复发起前状态与内容的依据） */
    record ManuscriptSnapshot(Long manuscriptId, ManuscriptStatus status, String title,
                              String content, List<String> tags, Instant contentUpdatedAt) {
    }

    // ---------------- 模板方法 ----------------

    public AgentResult executeRun(AgentRunRequest request) {
        if (request.instruction() == null || request.instruction().isBlank()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "写作指令不能为空");
        }
        budgetService.checkAndPublish(); // M4-8：预算阈值检查（不阻断，仅发布事件）
        AgentRun initial = new AgentRun();
        initial.setTaskType(request.taskType());
        initial.setStatus(AgentRun.STATUS_RUNNING);
        initial.setInstruction(request.instruction());
        initial.setManuscriptId(request.manuscriptId());
        AgentRun run = runRepository.save(initial);
        publishEvent(run);

        ManuscriptSnapshot snapshot = null;
        boolean slotAcquired = false;
        try {
            taskQueue.acquire(run.getId(), request.taskType());
            slotAcquired = true;

            snapshot = snapshotManuscript(request.manuscriptId());
            saveArtifact(run.getId(), AgentArtifact.TYPE_INSTRUCTION,
                    instructionArtifactJson(request.instruction(), snapshot));
            beforeCall(request, run);

            ModelConfig config = modelConfigRepository.findByTaskType(request.taskType())
                    .orElseThrow(() -> new BusinessException(ErrorCode.CONFIG_MISSING,
                            "任务档位不存在：" + request.taskType()));
            if (config.getProviderId() == null || config.getProviderId() == 0) {
                throw new BusinessException(ErrorCode.CONFIG_MISSING,
                        "任务档位 " + request.taskType() + " 尚未配置 Provider");
            }
            LlmProviderConfig primary = providerManager.requireProvider(config.getProviderId());
            AgentDefinition definition = agentFactory.definitionOf(request.taskType());
            String systemPrompt = definition == null ? null : definition.systemPromptFor(request.instruction());

            FaultToleranceExecutor.ExecutionResult<String> execution = faultTolerance.execute(
                    primary.getName(),
                    () -> callLlm(request.taskType(), primary.getId(), config.getModelName(),
                            systemPrompt, request.instruction()),
                    backupCalls(request.taskType(), primary, config.getModelName(),
                            systemPrompt, request.instruction()),
                    (primaryName, backupName) -> run.setDegradedFromProvider(primaryName));

            run.setRetryCount(execution.retryCount());
            run.setProviderId(config.getProviderId());
            run.setModel(config.getModelName());
            run.finish(AgentRun.STATUS_DONE, null);
            runRepository.save(run);
            saveArtifact(run.getId(), AgentArtifact.TYPE_GENERATION, execution.value());

            afterCall(request, run, execution);

            publishEvent(run);
            log.info("Agent 执行完成：runId={} taskType={} retry={} degraded={}",
                    run.getId(), request.taskType(), execution.retryCount(), execution.degradedFrom());
            return new AgentResult(execution.value(), run.getId(),
                    execution.retryCount(), execution.degradedFrom(), execution.usedName());
        } catch (Exception e) {
            run.finish(AgentRun.STATUS_FAILED,
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            runRepository.save(run);
            restoreSnapshot(snapshot);
            publishEvent(run);
            if (e instanceof BusinessException businessException) {
                throw businessException;
            }
            throw new BusinessException(ErrorCode.LLM_CALL_FAILED,
                    e.getMessage() == null ? "Agent 调用失败" : e.getMessage());
        } finally {
            AgentRunContext.clear();
            if (slotAcquired) {
                taskQueue.release();
            }
        }
    }

    // ---------------- 钩子（模板方法；默认空，M1-8 起子类覆盖） ----------------

    protected void beforeCall(AgentRunRequest request, AgentRun run) {
    }

    protected void afterCall(AgentRunRequest request, AgentRun run,
                             ExecutionResult<String> execution) {
    }

    // ---------------- 内部步骤 ----------------

    /** 单次 LLM 调用（容错层内执行；降级时以备用 providerId 装配，用量归属正确；M2-2 起挂载工具；M3-4/M4-1/M4-2 注入风格/窗口/长期记忆） */
    private String callLlm(String taskType, Long providerId, String model,
                           String systemPrompt, String instruction) {
        AgentDefinition definition = agentFactory.definitionOf(taskType);
        List<Object> tools = definition == null ? List.of() : definition.tools();

        StringBuilder system = new StringBuilder(systemPrompt == null ? "" : systemPrompt);
        // M3-4：风格片段注入（StyleContextService 准备，C-4/C-7）
        String styleContext = AgentRunContext.styleContext();
        if (styleContext != null && !styleContext.isBlank()) {
            system.append("\n\n").append(styleContext);
        }
        // M4-1：会话窗口注入（E-3，改稿会话场景；拍板#9 自研窗口）
        Long sessionId = AgentRunContext.currentSessionId();
        if (sessionId != null) {
            var window = memoryPort.loadRecentWindow(sessionId,
                    properties.getMemory().getShortTermWindowRounds());
            if (!window.isEmpty()) {
                system.append("\n\n【会话历史（最近消息，保持上下文连贯）】\n");
                for (var msg : window) {
                    system.append(msg.role()).append(": ").append(
                            msg.content().length() > 120
                                    ? msg.content().substring(0, 120) : msg.content()).append('\n');
                }
            }
        }
        // M4-2：长期记忆偏好注入（E-5，设计 5.8 读路径）
        // Candidate preferences must come from this run, not previously inferred preferences.
        boolean reflection = "RETRO".equals(taskType) && instruction.startsWith("【创作选择复盘】");
        var memoryHits = reflection ? List.<com.inkforge.memory.longterm.LongTermMemoryService.MemorySearchHit>of()
                : longTermMemoryService.searchRelevant(instruction,
                properties.getMemory().getLongTermTopK());
        if (!memoryHits.isEmpty()) {
            system.append("\n\n【用户写作偏好与历史结论】\n");
            for (var hit : memoryHits) {
                system.append("- [").append(hit.category()).append("] ")
                        .append(hit.content()).append('\n');
            }
        }

        var client = chatClientFactory.buildFor(
                taskType, providerId, model, system.toString(), null, null, tools);
        return client.prompt().user(instruction).call().content();
    }

    /** 备用调用列表：全部 backup Provider（排除主），同 model 同提示词（F-6） */
    private List<Map.Entry<String, CallTask<String>>> backupCalls(
            String taskType, LlmProviderConfig primary, String model,
            String systemPrompt, String instruction) {
        List<Map.Entry<String, CallTask<String>>> backups = new ArrayList<>();
        for (LlmProviderConfig backup : providerRepository.findAll()) {
            if (backup.isBackup() && !backup.getId().equals(primary.getId())) {
                backups.add(Map.entry(backup.getName(),
                        (CallTask<String>) () -> callLlm(taskType, backup.getId(), model,
                                systemPrompt, instruction)));
            }
        }
        return backups;
    }

    private ManuscriptSnapshot snapshotManuscript(Long manuscriptId) {
        if (manuscriptId == null) {
            return null;
        }
        Manuscript manuscript = manuscriptRepository.findByIdAndDeletedAtIsNull(manuscriptId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MANUSCRIPT_NOT_FOUND,
                        "id=" + manuscriptId));
        return new ManuscriptSnapshot(manuscript.getId(), manuscript.getStatus(),
                manuscript.getTitle(), manuscript.getContent(), manuscript.getTags(),
                manuscript.getContentUpdatedAt());
    }

    /** H-6 失败终态：稿件回发起前状态与内容（系统级恢复，不经状态机转移校验，留痕状态日志） */
    private void restoreSnapshot(ManuscriptSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        try {
            Manuscript manuscript = manuscriptRepository
                    .findById(snapshot.manuscriptId()).orElse(null);
            if (manuscript == null) {
                return;
            }
            ManuscriptStatus before = manuscript.getStatus();
            manuscript.applyStatus(snapshot.status());
            manuscript.setTitle(snapshot.title());
            manuscript.setContent(snapshot.content());
            manuscript.setTags(snapshot.tags());
            manuscript.setContentUpdatedAt(snapshot.contentUpdatedAt());
            manuscriptRepository.save(manuscript);
            statusLogRepository.save(StatusLog.of(manuscript.getId(), before,
                    snapshot.status(), TransitionTrigger.SYSTEM,
                    "Agent 任务失败，恢复发起前快照"));
            log.warn("稿件快照恢复：manuscriptId={} {}→{}（H-6）",
                    manuscript.getId(), before, snapshot.status());
        } catch (Exception e) {
            log.error("快照恢复失败（不影响失败终态判定）：{}", e.getMessage());
        }
    }

    private String instructionArtifactJson(String instruction, ManuscriptSnapshot snapshot) {
        try {
            return objectMapper.writeValueAsString(Map.of(
                    "instruction", instruction,
                    "snapshot", snapshot == null ? Map.of() : Map.of(
                            "manuscriptId", snapshot.manuscriptId(),
                            "status", snapshot.status().name(),
                            "title", snapshot.title() == null ? "" : snapshot.title(),
                            "content", snapshot.content() == null ? "" : snapshot.content(),
                            "contentUpdatedAt", snapshot.contentUpdatedAt().toString())));
        } catch (Exception e) {
            return "{\"instruction\":\"" + instruction.replace("\"", "'") + "\"}";
        }
    }

    // ---------------- 流式路径（任务 M1-7） ----------------

    /**
     * 流式执行：STAGE(THINKING→GENERATING) → DELTA(段落增量) → DONE；
     * 异常 → ERROR(retryable)；客户端断开 → CANCELLED + 快照恢复（不残留半成品）。
     * DONE 的 versionNo/usage 由 M1-8 WriterAgent 接管写稿件后填实（此处占位 null）。
     */
    public Flux<AgentStreamEvent> executeRunStreaming(AgentRunRequest request) {
        if (request.instruction() == null || request.instruction().isBlank()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "写作指令不能为空");
        }
        AgentRun initial = new AgentRun();
        initial.setTaskType(request.taskType());
        initial.setStatus(AgentRun.STATUS_RUNNING);
        initial.setInstruction(request.instruction());
        initial.setManuscriptId(request.manuscriptId());
        AgentRun run = runRepository.save(initial);
        publishEvent(run);

        ModelConfig config = modelConfigRepository.findByTaskType(request.taskType())
                .orElseThrow(() -> new BusinessException(ErrorCode.CONFIG_MISSING,
                        "任务档位不存在：" + request.taskType()));
        if (config.getProviderId() == null || config.getProviderId() == 0) {
            throw new BusinessException(ErrorCode.CONFIG_MISSING,
                    "任务档位 " + request.taskType() + " 尚未配置 Provider");
        }

        return Flux.defer(() -> {
            final AtomicBoolean slotAcquired = new AtomicBoolean(false);
            ManuscriptSnapshot snapshot = null;
            try {
                taskQueue.acquire(run.getId(), request.taskType());
                slotAcquired.set(true);
                AgentRunContext.setRunId(run.getId()); // M2-2：工具落 TOOL_RESULT 关联当前 run
                snapshot = snapshotManuscript(request.manuscriptId());
                saveArtifact(run.getId(), AgentArtifact.TYPE_INSTRUCTION,
                        instructionArtifactJson(request.instruction(), snapshot));
            } catch (Exception e) {
                run.finish(AgentRun.STATUS_FAILED, e.getMessage());
                runRepository.save(run);
                publishEvent(run);
                return Flux.just(AgentStreamEvent.error("20000",
                        e.getMessage() == null ? "任务槽获取失败" : e.getMessage(), true));
            }
            final ManuscriptSnapshot capturedSnapshot = snapshot;

            StreamParagraphAggregator aggregator = new StreamParagraphAggregator();
            StringBuilder fullContent = new StringBuilder();

            AgentDefinition definition = agentFactory.definitionOf(request.taskType());
            String systemPrompt = definition == null ? null : definition.systemPromptFor(request.instruction());

            Flux<String> contentFlux = chatClientFactory
                    .buildFor(request.taskType(), config.getProviderId(), config.getModelName(),
                            systemPrompt, config.getTemperature(), config.getMaxTokens(),
                            definition == null ? List.of() : definition.tools())
                    .prompt().user(request.instruction()).stream().content();

            return Flux.concat(
                    Flux.just(AgentStreamEvent.stage("THINKING"),
                            AgentStreamEvent.stage("GENERATING")),
                    contentFlux
                            .doOnNext(fullContent::append)
                            .concatMap(chunk -> Flux.fromIterable(aggregator.offer(chunk)))
                            .map(delta -> AgentStreamEvent.delta(delta.paragraph(), delta.text())),
                    Flux.defer(() -> {
                        run.finish(AgentRun.STATUS_DONE, null);
                        runRepository.save(run);
                        saveArtifact(run.getId(), AgentArtifact.TYPE_GENERATION,
                                fullContent.toString());
                        afterCall(request, run, new ExecutionResult<>(
                                fullContent.toString(), 0, null, "primary"));
                        publishEvent(run);
                        log.info("流式执行完成：runId={} taskType={}", run.getId(), request.taskType());
                        return Flux.just(AgentStreamEvent.done(run.getId(), null, null));
                    }))
                    .onErrorResume(e -> {
                        run.finish(AgentRun.STATUS_FAILED,
                                e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
                        runRepository.save(run);
                        restoreSnapshot(capturedSnapshot);
                        publishEvent(run);
                        return Flux.just(AgentStreamEvent.error("20001",
                                e.getMessage() == null ? "流式调用失败" : e.getMessage(), true));
                    })
                    .doOnCancel(() -> {
                        // 客户端断开 → 任务取消（同中断语义，不产生孤儿任务）
                        run.finish(AgentRun.STATUS_CANCELLED, "客户端断开");
                        runRepository.save(run);
                        restoreSnapshot(capturedSnapshot);
                        publishEvent(run);
                        log.warn("流式任务已取消（客户端断开）：runId={}", run.getId());
                    })
                    .doFinally(signal -> {
                        AgentRunContext.clear();
                        if (slotAcquired.get()) {
                            taskQueue.release();
                        }
                    });
        });
    }

    private void saveArtifact(Long runId, String type, String content) {
        artifactRepository.save(AgentArtifact.of(runId, type, content));
    }

    private void publishEvent(AgentRun run) {
        eventPublisher.publishEvent(new AgentRunEvent(this, run.getId(),
                run.getTaskType(), run.getStatus(),
                run.getDegradedFromProvider(), run.getErrorMsg()));
    }
}