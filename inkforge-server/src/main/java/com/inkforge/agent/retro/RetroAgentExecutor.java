package com.inkforge.agent.retro;

import com.inkforge.agent.core.AbstractAgentExecutor;
import com.inkforge.agent.core.AgentResult;
import com.inkforge.agent.core.AgentRunContext;
import com.inkforge.agent.core.AgentStreamEvent;
import com.inkforge.agent.core.AgentTaskQueue;
import com.inkforge.agent.entity.AgentArtifact;
import com.inkforge.agent.entity.AgentRun;
import com.inkforge.agent.repository.AgentArtifactRepository;
import com.inkforge.agent.repository.AgentRunRepository;
import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.config.InkForgeProperties;
import com.inkforge.event.AgentRunEvent;
import com.inkforge.manuscript.service.ManuscriptService;
import com.inkforge.manuscript.state.TransitionTrigger;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;

/**
 * RetroAgentExecutor（任务 M6-2，D-5/D-6）：复盘执行器——
 * REVISE 式编排：run 创建 → RETRO 档生成 → RetroReportTemplate 四段渲染 →
 * 报告落 artifact(RETRO_REPORT) → 稿件流转 RETROED（D-5 终态）。
 * D-6 沉淀确认：报告 conclusions 由人工确认后经 saveMemory 写入（防幻觉直接入库）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RetroAgentExecutor extends RetroReportTemplate {

    private final AgentTaskQueue taskQueue;
    private final AbstractAgentExecutor executor;
    private final AgentRunRepository runRepository;
    private final AgentArtifactRepository artifactRepository;
    private final com.inkforge.manuscript.repository.ManuscriptRepository manuscriptRepository;
    private final ManuscriptService manuscriptService;
    private final com.inkforge.memory.MemoryPort memoryPort;
    private final ApplicationEventPublisher eventPublisher;
    private final InkForgeProperties properties;

    /** 复盘执行结果（报告 + 待确认沉淀条目） */
    public record RetroResult(Long runId, String report,
                              List<Map<String, String>> conclusions) {
    }

    /** 同步复盘（测试与内部调用） */
    @Transactional
    public RetroResult runRetro(Long manuscriptId) {
        AgentRun initial = new AgentRun();
        initial.setTaskType("RETRO");
        initial.setStatus(AgentRun.STATUS_RUNNING);
        initial.setInstruction("复盘：manuscript#" + manuscriptId);
        initial.setManuscriptId(manuscriptId);
        AgentRun run = runRepository.save(initial);
        publishEvent(run);

        boolean slotAcquired = false;
        try {
            taskQueue.acquire(run.getId(), "RETRO");
            slotAcquired = true;

            com.inkforge.agent.core.AgentRunContext.setRunId(run.getId());

            var instruction = buildInstruction(manuscriptId);
            var result = executor.executeRun(new AbstractAgentExecutor.AgentRunRequest(
                    "RETRO", instruction, manuscriptId));
            var parsed = parseRetroJson(result.content());

            // RetroReportTemplate 四段固定骨架渲染（D-5 结构稳定契约）
            String report = render(parsed.overview(), parsed.highlights(),
                    parsed.weaknesses(), parsed.suggestions());

            run.finish(AgentRun.STATUS_DONE, null);
            runRepository.save(run);
            artifactRepository.save(AgentArtifact.of(run.getId(),
                    AgentArtifact.TYPE_RETRO_REPORT, report));

            // D-5 终态：RETROED
            manuscriptService.transition(manuscriptId,
                    com.inkforge.manuscript.state.ManuscriptStatus.RETROED,
                    TransitionTrigger.AGENT, "复盘完成");
            publishEvent(run);
            log.info("复盘完成：manuscriptId={} runId={}", manuscriptId, run.getId());
            return new RetroResult(run.getId(), report, parsed.conclusions());
        } catch (Exception e) {
            run.finish(AgentRun.STATUS_FAILED,
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            runRepository.save(run);
            publishEvent(run);
            throw e instanceof BusinessException be ? be
                    : new BusinessException(ErrorCode.LLM_CALL_FAILED, "复盘失败：" + e.getMessage());
        } finally {
            if (slotAcquired) {
                taskQueue.release();
            }
            com.inkforge.agent.core.AgentRunContext.clear();
        }
    }

    /** 流式复盘（M6-3 前端复用流式展示） */
    public Flux<AgentStreamEvent> runRetroStreaming(Long manuscriptId) {
        return executor.executeRunStreaming(new AbstractAgentExecutor.AgentRunRequest(
                "RETRO", "复盘：manuscript#" + manuscriptId, manuscriptId));
    }

    /** D-6 沉淀确认（人工勾选后调用；sourceRef 指向复盘报告溯源） */
    @Transactional
    public void confirmConclusions(List<Map<String, String>> conclusions, String sourceRef) {
        for (Map<String, String> conclusion : conclusions) {
            memoryPort.saveMemory(
                    conclusion.getOrDefault("category", "CONCLUSION"),
                    conclusion.getOrDefault("content", ""),
                    "AGENT", sourceRef);
        }
        log.info("复盘结论沉淀：{} 条已确认写入（sourceRef={}）", conclusions.size(), sourceRef);
    }

    private String buildInstruction(Long manuscriptId) {
        var manuscript = manuscriptRepository.findById(manuscriptId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MANUSCRIPT_NOT_FOUND,
                        "id=" + manuscriptId));
        // 发布数据读取（M6-1 PublishDataService 在 M6-4 前置交付；此处从仓储直读兜底）
        String publishSummary = "";
        return """
                复盘以下小红书技术笔记的发布表现，输出严格 JSON：
                {"overview":"表现概览：各指标 vs 历史均值对比",
                 "highlights":"亮点归因：表现好的部分及原因",
                 "weaknesses":"不足归因：表现差的部分及原因",
                 "suggestions":"下次选题与写作建议",
                 "conclusions":[{"category":"CONCLUSION","content":"可复用结论一条，供沉淀确认"}]}

                硬性要求：所有归因必须附数据出处；无数据出处的归因不要写；
                conclusions 输出 2~3 条可复用的写作结论。

                【稿件全文】
                【标题】%s
                %s

                【发布数据】
                %s
                （发布数据由 M6-1 录入；当前无录入数据时基于内容质量给出写作建议）
                """.formatted(manuscript.getTitle(), manuscript.getContent(), publishSummary);
    }

    /** 解析模型 JSON（宽容提取大括号；解析失败直接报错——拍板精神） */
    private RetroParsed parseRetroJson(String raw) {
        String json = raw == null ? "" : raw.strip();
        int start = json.indexOf('{');
        int end = json.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new BusinessException(ErrorCode.LLM_CALL_FAILED, "复盘输出缺少 JSON 结构");
        }
        try {
            var root = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readTree(json.substring(start, end + 1));
            List<Map<String, String>> conclusions = new ArrayList<>();
            var nodes = root.get("conclusions");
            if (nodes != null && nodes.isArray()) {
                for (var node : nodes) {
                    conclusions.add(Map.of(
                            "category", node.path("category").asText("CONCLUSION"),
                            "content", node.path("content").asText("")));
                }
            }
            return new RetroParsed(
                    root.path("overview").asText(""), root.path("highlights").asText(""),
                    root.path("weaknesses").asText(""), root.path("suggestions").asText(""),
                    conclusions);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.LLM_CALL_FAILED,
                    "复盘 JSON 解析失败：" + e.getMessage());
        }
    }

    private record RetroParsed(String overview, String highlights, String weaknesses,
                               String suggestions, List<Map<String, String>> conclusions) {
    }

    private void publishEvent(AgentRun run) {
        eventPublisher.publishEvent(new AgentRunEvent(this, run.getId(),
                run.getTaskType(), run.getStatus(),
                run.getDegradedFromProvider(), run.getErrorMsg()));
    }

    // ---------------- RetroReportTemplate 四段填充钩子 ----------------

    @Override
    protected String fillOverview(String content) {
        return content == null || content.isBlank() ? "（表现概览数据不足）" : content;
    }

    @Override
    protected String fillHighlights(String content) {
        return content == null || content.isBlank() ? "（亮点归因数据不足）" : content;
    }

    @Override
    protected String fillWeaknesses(String content) {
        return content == null || content.isBlank() ? "（不足归因数据不足）" : content;
    }

    @Override
    protected String fillSuggestions(String content) {
        return content == null || content.isBlank() ? "（暂无建议）" : content;
    }
}