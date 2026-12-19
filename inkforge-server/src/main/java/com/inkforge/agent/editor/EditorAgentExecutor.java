package com.inkforge.agent.editor;

import com.inkforge.agent.core.AgentResult;
import com.inkforge.agent.core.AgentStreamEvent;
import com.inkforge.agent.entity.AgentArtifact;
import com.inkforge.agent.entity.AgentRun;
import com.inkforge.agent.repository.AgentArtifactRepository;
import com.inkforge.agent.repository.AgentRunRepository;
import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.config.InkForgeProperties;
import com.inkforge.event.AgentRunEvent;
import com.inkforge.manuscript.entity.Manuscript;
import com.inkforge.manuscript.repository.ManuscriptRepository;
import com.inkforge.manuscript.service.ManuscriptService;
import com.inkforge.manuscript.state.ManuscriptStatus;
import com.inkforge.manuscript.state.TransitionTrigger;
import com.inkforge.review.ReviewContext;
import com.inkforge.review.ReviewRuleChain;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * EditorAgentExecutor（任务 M1-11）：调度审稿责任链——
 * 创建 EDITOR run → 全量执行 ReviewRuleChain（确定性 + LLM 规则）→
 * REVIEW_ITEM 逐条推送（流式通道）→ 聚合报告落 artifact(REVIEW_REPORT) →
 * B-6 流转：存在 FAIL → TO_REVISE；无 FAIL（WARN 不阻断）→ FINAL_REVIEW。
 * 审稿耗时与 60s 基线（NFR-4）比对记录。
 */
@Slf4j
@Component
public class EditorAgentExecutor {

    /** 审稿全流程耗时基线（NFR-4） */
    static final long REVIEW_BASELINE_MS = 60_000;

    private final ReviewRuleChain reviewRuleChain;
    private final ManuscriptRepository manuscriptRepository;
    private final ManuscriptService manuscriptService;
    private final AgentRunRepository runRepository;
    private final AgentArtifactRepository artifactRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final InkForgeProperties properties;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public EditorAgentExecutor(ReviewRuleChain reviewRuleChain,
                               ManuscriptRepository manuscriptRepository,
                               ManuscriptService manuscriptService,
                               AgentRunRepository runRepository,
                               AgentArtifactRepository artifactRepository,
                               ApplicationEventPublisher eventPublisher,
                               InkForgeProperties properties) {
        this.reviewRuleChain = reviewRuleChain;
        this.manuscriptRepository = manuscriptRepository;
        this.manuscriptService = manuscriptService;
        this.runRepository = runRepository;
        this.artifactRepository = artifactRepository;
        this.eventPublisher = eventPublisher;
        this.properties = properties;
    }

    /** 同步审稿（测试与内部调用；超出基线告警不阻断） */
    public AgentResult reviewManuscript(Long manuscriptId) {
        return runReview(manuscriptId, null).result();
    }

    /** 流式审稿：REVIEW_ITEM 逐条推送（每条规则完成即达订阅端），终态 DONE 帧 */
    public Flux<AgentStreamEvent> reviewManuscriptStreaming(Long manuscriptId) {
        return Flux.create(sink -> {
            try {
                runReview(manuscriptId, sink::next);
            } catch (Exception e) {
                sink.next(AgentStreamEvent.error("20001",
                        e.getMessage() == null ? "审稿失败" : e.getMessage(), true));
            }
            sink.complete();
        });
    }

    /** 同步包装（供非阻塞场景取 Mono） */
    public Mono<AgentResult> reviewManuscriptMono(Long manuscriptId) {
        return Mono.fromSupplier(() -> runReview(manuscriptId, null).result());
    }

    /**
     * 审稿核心编排：forward 非空时逐事件回调（STAGE/REVIEW_ITEM/DONE）。
     */
    private ReviewOutcome runReview(Long manuscriptId, Consumer<AgentStreamEvent> forward) {
        Manuscript manuscript = manuscriptRepository.findByIdAndDeletedAtIsNull(manuscriptId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MANUSCRIPT_NOT_FOUND,
                        "id=" + manuscriptId));

        AgentRun initial = new AgentRun();
        initial.setTaskType("EDITOR");
        initial.setStatus(AgentRun.STATUS_RUNNING);
        initial.setInstruction("审稿：manuscript#" + manuscriptId);
        initial.setManuscriptId(manuscriptId);
        AgentRun run = runRepository.save(initial);
        publishEvent(run);

        Instant start = Instant.now();
        try {
            forward(forward, AgentStreamEvent.stage("THINKING"));

            ReviewContext ctx = new ReviewContext(manuscript.getTitle(),
                    manuscript.getContent(), manuscript.getTags(),
                    properties.getReview(),
                    result -> forward(forward, AgentStreamEvent.reviewItem(
                            result.ruleId(), result.conclusion(), result.problem(),
                            result.location(), result.suggestion())));

            reviewRuleChain.execute(ctx);
            long durationMs = Duration.between(start, Instant.now()).toMillis();

            String verdict = ctx.hasFail() ? "TO_REVISE" : "FINAL_REVIEW";
            String reportJson = reportJson(ctx, verdict, durationMs);
            artifactRepository.save(AgentArtifact.of(run.getId(),
                    AgentArtifact.TYPE_REVIEW_REPORT, reportJson));

            // B-6 流转：FAIL → TO_REVISE；无 FAIL（WARN 不阻断）→ FINAL_REVIEW
            manuscriptService.transition(manuscriptId,
                    ManuscriptStatus.valueOf(verdict), TransitionTrigger.AGENT,
                    "审稿完成：" + countConclusion(ctx, "FAIL") + " FAIL / "
                            + countConclusion(ctx, "WARN") + " WARN");

            run.finish(AgentRun.STATUS_DONE, null);
            runRepository.save(run);
            publishEvent(run);
            if (durationMs > REVIEW_BASELINE_MS) {
                log.warn("审稿耗时 {}ms 超过 60s 基线（NFR-4）", durationMs);
            }

            AgentStreamEvent doneEvent = new AgentStreamEvent(AgentStreamEvent.DONE,
                    Map.of("runId", run.getId(), "verdict", verdict,
                            "durationMs", durationMs));
            forward(forward, doneEvent);
            log.info("审稿完成：manuscriptId={} verdict={} duration={}ms",
                    manuscriptId, verdict, durationMs);
            return new ReviewOutcome(
                    new AgentResult(reportJson, run.getId(), 0, null, "editor"),
                    List.of(doneEvent));
        } catch (Exception e) {
            run.finish(AgentRun.STATUS_FAILED,
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            runRepository.save(run);
            publishEvent(run);
            if (forward != null) {
                forward.accept(AgentStreamEvent.error("20001",
                        e.getMessage() == null ? "审稿失败" : e.getMessage(), true));
            }
            throw e instanceof BusinessException be
                    ? be
                    : new BusinessException(ErrorCode.LLM_CALL_FAILED,
                    "审稿执行失败：" + e.getMessage());
        }
    }

    private record ReviewOutcome(AgentResult result, List<AgentStreamEvent> extraEvents) {
    }

    private static void forward(Consumer<AgentStreamEvent> forward, AgentStreamEvent event) {
        if (forward != null) {
            forward.accept(event);
        }
    }

    private long countConclusion(ReviewContext ctx, String conclusion) {
        return ctx.getResults().stream()
                .filter(r -> conclusion.equals(r.conclusion())).count();
    }

    private String reportJson(ReviewContext ctx, String verdict, long durationMs) {
        try {
            List<Map<String, Object>> items = new ArrayList<>();
            ctx.getResults().forEach(r -> items.add(new LinkedHashMap<>(Map.of(
                    "ruleId", r.ruleId(),
                    "conclusion", r.conclusion(),
                    "problem", r.problem(),
                    "location", r.location(),
                    "suggestion", r.suggestion()))));
            return objectMapper.writeValueAsString(Map.of(
                    "verdict", verdict,
                    "durationMs", durationMs,
                    "items", items));
        } catch (Exception e) {
            return "{\"error\":\"报告序列化失败\"}";
        }
    }

    private void publishEvent(AgentRun run) {
        eventPublisher.publishEvent(new AgentRunEvent(this, run.getId(),
                run.getTaskType(), run.getStatus(),
                run.getDegradedFromProvider(), run.getErrorMsg()));
    }
}