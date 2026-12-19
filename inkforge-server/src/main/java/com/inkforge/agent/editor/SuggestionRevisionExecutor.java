package com.inkforge.agent.editor;

import com.inkforge.agent.core.AbstractAgentExecutor;
import com.inkforge.agent.core.AgentResult;
import com.inkforge.agent.core.AgentTaskQueue;
import com.inkforge.agent.core.FaultToleranceExecutor;
import com.inkforge.agent.entity.AgentArtifact;
import com.inkforge.agent.entity.AgentRun;
import com.inkforge.agent.repository.AgentArtifactRepository;
import com.inkforge.agent.repository.AgentRunRepository;
import com.inkforge.agent.writer.ArticleParser;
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
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * SuggestionRevisionExecutor（任务 M1-12，B-7）：采纳建议改稿执行器——
 * 读最新审稿报告（REVIEW_REPORT）→ 构造改稿指令（稿件全文 + 建议清单）→
 * REVISE 档 Agent 运行 → 产出写稿件 + 新版本 source=AGENT_REVISE。
 * 报告驱动的一次性改稿（M4 多轮对话式改稿后置）。
 */
@Slf4j
@Component
public class SuggestionRevisionExecutor extends AbstractAgentExecutor {

    private final VersionService versionService;
    private final ManuscriptRepository manuscriptRepository;
    private final AgentRunRepository runRepository;
    private final AgentArtifactRepository artifactRepository;
    private final InkForgeProperties properties;

    private final ThreadLocal<ArticleParser.ParsedArticle> lastParse = new ThreadLocal<>();

    public SuggestionRevisionExecutor(
            AgentTaskQueue taskQueue,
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
        this.runRepository = runRepository;
        this.artifactRepository = artifactRepository;
        this.properties = properties;
    }

    /** 改稿执行结果 */
    public record RevisionResult(Long runId, Long manuscriptId, Long versionId,
                                 int versionNo, List<String> appliedViolations) {
    }

    /**
     * 采纳建议改稿（B-7）：按最新审稿报告逐条修订 → 写稿件 + AGENT_REVISE 版本。
     *
     * @throws BusinessException 无审稿报告（20003）或改稿输出无结构（20001）
     */
    public RevisionResult adoptSuggestions(Long manuscriptId) {
        Manuscript manuscript = manuscriptRepository.findByIdAndDeletedAtIsNull(manuscriptId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MANUSCRIPT_NOT_FOUND,
                        "id=" + manuscriptId));
        String reportSuggestions = latestReportSuggestions(manuscriptId);

        String instruction = """
                请根据以下审稿建议清单修订稿件全文。

                【审稿建议清单】
                %s

                【稿件全文】
                【标题】%s
                %s
                【标签】%s

                要求：逐条落实建议；保持未提及部分原样；输出格式与输入完全一致。
                """.formatted(reportSuggestions,
                manuscript.getTitle(),
                manuscript.getContent() == null ? "" : manuscript.getContent(),
                String.join(" ", manuscript.getTags()));

        try {
            AgentResult agentResult = executeRun(new AgentRunRequest(
                    SuggestionRevisionDefinition.TASK_TYPE, instruction, manuscriptId));
            ArticleParser.ParsedArticle parsed = lastParse.get();
            if (parsed == null) {
                throw new BusinessException(ErrorCode.LLM_CALL_FAILED,
                        "改稿输出缺少规定格式（无【标题】/【标签】结构）");
            }
            // 改稿产出写入稿件 + AGENT_REVISE 版本（violations 人工兜底，审稿链会再次把关）
            manuscript.setTitle(parsed.title());
            manuscript.setContent(parsed.body());
            manuscript.setTags(parsed.tags());
            manuscript.setContentUpdatedAt(Instant.now().truncatedTo(ChronoUnit.SECONDS));
            manuscriptRepository.save(manuscript);

            var version = versionService.saveVersion(manuscriptId,
                    ManuscriptVersion.SOURCE_AGENT_REVISE, "采纳审稿建议改稿");
            log.info("采纳建议改稿完成：manuscriptId={} version={} violations={}",
                    manuscriptId, version.versionNo(), parsed.violations());
            return new RevisionResult(agentResult.runId(), manuscriptId,
                    version.id(), version.versionNo(), parsed.violations());
        } finally {
            lastParse.remove();
        }
    }

    /** 钩子覆盖：解析改稿产出并暂存 */
    @Override
    protected void afterCall(AgentRunRequest request, AgentRun run,
                             FaultToleranceExecutor.ExecutionResult<String> execution) {
        if (!SuggestionRevisionDefinition.TASK_TYPE.equals(request.taskType())) {
            return;
        }
        lastParse.set(ArticleParser.parse(execution.value(), properties.getReview()));
    }

    /** 最新一次成功审稿（EDITOR DONE）的 REVIEW_REPORT 建议清单文本 */
    private String latestReportSuggestions(Long manuscriptId) {
        var reportArtifact = runRepository
                .findByManuscriptIdOrderByStartedAtDesc(manuscriptId).stream()
                .filter(r -> "EDITOR".equals(r.getTaskType())
                        && AgentRun.STATUS_DONE.equals(r.getStatus()))
                .flatMap(r -> artifactRepository
                        .findByRunIdOrderByCreatedAtAsc(r.getId()).stream())
                .filter(a -> AgentArtifact.TYPE_REVIEW_REPORT.equals(a.getArtifactType()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.REVIEW_REPORT_NOT_FOUND,
                        "稿件尚无审稿报告，请先提交审稿"));
        try {
            var report = objectMapperMap(reportArtifact.getContent());
            return report;
        } catch (Exception e) {
            // JSON 解析失败兜底：原文截断作为建议清单
            return reportArtifact.getContent().length() > 1500
                    ? reportArtifact.getContent().substring(0, 1500)
                    : reportArtifact.getContent();
        }
    }

    private String objectMapperMap(String reportJson) {
        try {
            var root = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(reportJson);
            var items = root.get("items");
            StringBuilder sb = new StringBuilder();
            if (items != null && items.isArray()) {
                for (var item : items) {
                    String conclusion = item.path("conclusion").asText("");
                    if ("PASS".equals(conclusion) || "INACTIVE".equals(conclusion)) {
                        continue; // 只采纳需要修改的条目
                    }
                    sb.append("- [").append(item.path("ruleId").asText()).append("][")
                            .append(conclusion).append("] ")
                            .append(item.path("problem").asText()).append("（位置：")
                            .append(item.path("location").asText()).append("）→ 建议：")
                            .append(item.path("suggestion").asText()).append('\n');
                }
            }
            return sb.isEmpty()
                    ? "审稿报告无待修改项（但仍请通读全文做润色微调）"
                    : sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}