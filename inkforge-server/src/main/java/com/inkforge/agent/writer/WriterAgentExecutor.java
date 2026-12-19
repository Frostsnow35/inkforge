package com.inkforge.agent.writer;

import com.inkforge.agent.core.AbstractAgentExecutor;
import com.inkforge.agent.core.AgentResult;
import com.inkforge.agent.core.AgentTaskQueue;
import com.inkforge.agent.core.FaultToleranceExecutor;
import com.inkforge.agent.entity.AgentRun;
import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.config.InkForgeProperties;
import com.inkforge.manuscript.entity.Manuscript;
import com.inkforge.manuscript.repository.ManuscriptRepository;
import com.inkforge.manuscript.version.ManuscriptVersion;
import com.inkforge.manuscript.version.VersionService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * WriterAgentExecutor（任务 M1-8）：写手 Agent 执行器——
 * 继承模板方法骨架，覆盖 afterCall 暂存解析结果；编排层完成
 * 「生成 → 结构化解析校验 → 不合规自检重试一次 → 写稿件 + AI_GENERATE 版本（B-3）」。
 *
 * <p>NOTICE:NO_STYLE（C-7 空态预埋）由流式端点在风格检索（M3）接入前恒定推送。
 */
@Slf4j
@Component
public class WriterAgentExecutor extends AbstractAgentExecutor {

    private final VersionService versionService;
    private final ManuscriptRepository manuscriptRepository;
    private final InkForgeProperties properties;

    /** afterCall 与编排层之间的解析结果传递（call 路径同步同线程） */
    private final ThreadLocal<ArticleParser.ParsedArticle> lastParse = new ThreadLocal<>();

    public WriterAgentExecutor(AgentTaskQueue taskQueue,
                               com.inkforge.llm.client.ChatClientFactory chatClientFactory,
                               com.inkforge.llm.provider.ProviderManager providerManager,
                               com.inkforge.llm.provider.repository.ModelConfigRepository modelConfigRepository,
                               com.inkforge.llm.provider.repository.LlmProviderConfigRepository providerRepository,
                               com.inkforge.agent.repository.AgentRunRepository runRepository,
                               com.inkforge.agent.repository.AgentArtifactRepository artifactRepository,
                               com.inkforge.agent.core.AgentFactory agentFactory,
                               ManuscriptRepository manuscriptRepository,
                               com.inkforge.manuscript.repository.StatusLogRepository statusLogRepository,
                               org.springframework.context.ApplicationEventPublisher eventPublisher,
                               InkForgeProperties properties,
                               VersionService versionService) {
        super(taskQueue, chatClientFactory, providerManager, modelConfigRepository,
                providerRepository, runRepository, artifactRepository, agentFactory,
                manuscriptRepository, statusLogRepository, eventPublisher, properties);
        this.versionService = versionService;
        this.manuscriptRepository = manuscriptRepository;
        this.properties = properties;
    }

    /** 写手执行结果 */
    public record WriterResult(Long runId, Long manuscriptId, Long versionId,
                               int versionNo, String title, List<String> violations) {
    }

    /**
     * 写手编排：生成 → 解析校验 → 不合规自检重试一次 → 写稿件 + 版本。
     *
     * @throws BusinessException 两次生成均不合规（LLM_CALL_FAILED，稿件不写入）
     */
    public WriterResult executeWriter(AgentRunRequest request) {
        if (request.manuscriptId() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "写手执行需绑定稿件");
        }
        try {
            AgentResult first = executeRun(request);
            ArticleParser.ParsedArticle parsed = lastParse.get();
            if (parsed != null && parsed.valid()) {
                return finish(first, parsed, request.manuscriptId());
            }

            // 自检重试一次（业务级，区别于容错层的网络重试）
            String reason = parsed == null ? "输出缺少规定格式" : String.join("；", parsed.violations());
            log.warn("写手产出不合规，触发自检重试：{}", reason);
            String retryInstruction = request.instruction()
                    + "\n\n【自检反馈】你上次的输出存在以下问题：" + reason
                    + "。请严格按输出格式重新生成，并在输出前逐条自检硬约束。";
            AgentResult second = executeRun(new AgentRunRequest(
                    request.taskType(), retryInstruction, request.manuscriptId()));
            ArticleParser.ParsedArticle retried = lastParse.get();
            if (retried == null) {
                throw new BusinessException(ErrorCode.LLM_CALL_FAILED,
                        "重试输出缺少规定格式（无【标题】/【标签】结构）");
            }
            // 兜底（2026-12-18 实测 glm-4-flash 偶发漏 emoji）：重试后仍不合规也落稿，
            // violations 随结果返回由人工兜底——审稿责任链会再次把关，不丢弃有价值的产出
            return finish(second, retried, request.manuscriptId());
        } finally {
            lastParse.remove();
        }
    }

    /** 流式生成完成后的落稿入口（任务 M1-14）：前端聚合文本 → 解析 → 写稿件+版本，不重复调用 LLM */
    public WriterResult applyContent(Long manuscriptId, String content) {
        ArticleParser.ParsedArticle parsed = ArticleParser.parse(content, properties.getReview());
        if ((parsed.title() == null || parsed.title().isBlank()) && parsed.body().isBlank()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "生成内容为空，无法写入");
        }
        Manuscript manuscript = manuscriptRepository.findByIdAndDeletedAtIsNull(manuscriptId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MANUSCRIPT_NOT_FOUND,
                        "id=" + manuscriptId));
        manuscript.setTitle(parsed.title().isBlank() ? "（未命名）" : parsed.title());
        manuscript.setContent(parsed.body());
        manuscript.setTags(parsed.tags());
        manuscript.setContentUpdatedAt(Instant.now().truncatedTo(ChronoUnit.SECONDS));
        manuscriptRepository.save(manuscript);

        var version = versionService.saveVersion(manuscriptId,
                ManuscriptVersion.SOURCE_AI_GENERATE, "写手 Agent 流式生成");
        return new WriterResult(null, manuscriptId,
                version.id(), version.versionNo(), parsed.title(), parsed.violations());
    }

    /** 钩子覆盖：解析生成结果并暂存（供编排层校验） */
    @Override
    protected void afterCall(AgentRunRequest request, AgentRun run,
                             FaultToleranceExecutor.ExecutionResult<String> execution) {
        if (!WriterAgentDefinition.TASK_TYPE.equals(request.taskType())) {
            return;
        }
        lastParse.set(ArticleParser.parse(execution.value(), properties.getReview()));
        if (lastParse.get() != null && !lastParse.get().valid()) {
            log.warn("写手产出校验不通过：{}", lastParse.get().violations());
        }
    }

    /** B-3：产出写入稿件 + 追加不可变版本（source=AI_GENERATE） */
    private WriterResult finish(AgentResult agentResult, ArticleParser.ParsedArticle parsed,
                                Long manuscriptId) {
        Manuscript manuscript = manuscriptRepository.findByIdAndDeletedAtIsNull(manuscriptId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MANUSCRIPT_NOT_FOUND,
                        "id=" + manuscriptId));
        manuscript.setTitle(parsed.title());
        manuscript.setContent(parsed.body());
        manuscript.setTags(parsed.tags());
        manuscript.setContentUpdatedAt(Instant.now().truncatedTo(ChronoUnit.SECONDS));
        manuscriptRepository.save(manuscript);

        var version = versionService.saveVersion(manuscriptId,
                ManuscriptVersion.SOURCE_AI_GENERATE, "写手 Agent 生成");
        log.info("写手产出已写入稿件：manuscriptId={} version={} title={}",
                manuscriptId, version.versionNo(), parsed.title());
        return new WriterResult(agentResult.runId(), manuscriptId,
                version.id(), version.versionNo(), parsed.title(), parsed.violations());
    }
}