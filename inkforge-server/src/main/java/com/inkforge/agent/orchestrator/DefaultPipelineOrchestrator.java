package com.inkforge.agent.orchestrator;

import com.inkforge.agent.core.AbstractAgentExecutor;
import com.inkforge.agent.core.AgentRunContext;
import com.inkforge.agent.core.AgentTaskQueue;
import com.inkforge.agent.editor.EditorAgentExecutor;
import com.inkforge.agent.orchestrator.entity.PipelineRun;
import com.inkforge.agent.orchestrator.entity.PipelineStep;
import com.inkforge.agent.orchestrator.repository.PipelineRunRepository;
import com.inkforge.agent.orchestrator.repository.PipelineStepRepository;
import com.inkforge.agent.planner.PlannerAgentExecutor;
import com.inkforge.agent.writer.WriterAgentExecutor;
import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.event.AgentRunEvent;
import com.inkforge.manuscript.service.ManuscriptService;
import com.inkforge.topic.entity.Topic;
import com.inkforge.topic.service.TopicService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/**
 * 流水线编排器第一实现（任务 M4-5/M4-6，G-3~G-5；OrchestratorPort 第一实现）：
 * G-3 顺序编排 PLANNER→WRITER→EDITOR（上一步产物自动作为下一步输入，无人工触发）；
 * G-4 中断（置标志，当前步完成本次调用后停止）/恢复（跳过 DONE 步骤，零重复 Token）；
 * 流水线算 1 个任务槽（NFR-5）。
 * M5-4 切换：inkforge.orchestrator.kernel=handwritten 时由 HandwrittenOrchestrator 接管。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "inkforge.orchestrator.kernel",
        havingValue = "default", matchIfMissing = true)
public class DefaultPipelineOrchestrator implements OrchestratorPort {

    private final PipelineRunRepository runRepository;
    private final PipelineStepRepository stepRepository;
    private final AgentTaskQueue taskQueue;
    private final AbstractAgentExecutor executor;
    private final PlannerAgentExecutor plannerAgentExecutor;
    private final WriterAgentExecutor writerAgentExecutor;
    private final EditorAgentExecutor editorAgentExecutor;
    private final TopicService topicService;
    private final ManuscriptService manuscriptService;
    private final ApplicationEventPublisher eventPublisher;

    /** 中断标志（runId → flag）：步骤边界与调用返回后检查 */
    private final Map<Long, AtomicBoolean> interruptFlags = new ConcurrentHashMap<>();

    public DefaultPipelineOrchestrator(
            PipelineRunRepository runRepository,
            PipelineStepRepository stepRepository,
            AgentTaskQueue taskQueue,
            AbstractAgentExecutor executor,
            PlannerAgentExecutor plannerAgentExecutor,
            WriterAgentExecutor writerAgentExecutor,
            EditorAgentExecutor editorAgentExecutor,
            TopicService topicService,
            ManuscriptService manuscriptService,
            ApplicationEventPublisher eventPublisher) {
        this.runRepository = runRepository;
        this.stepRepository = stepRepository;
        this.taskQueue = taskQueue;
        this.executor = executor;
        this.plannerAgentExecutor = plannerAgentExecutor;
        this.writerAgentExecutor = writerAgentExecutor;
        this.editorAgentExecutor = editorAgentExecutor;
        this.topicService = topicService;
        this.manuscriptService = manuscriptService;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public Long start(PipelineStartRequest request) {
        PipelineRun run = new PipelineRun();
        run.setPipelineType("FULL");
        run.setStatus(PipelineRun.STATUS_RUNNING);
        run.setCurrentStep(0);
        PipelineRun savedRun = runRepository.save(run);

        String[][] stepDefs = {{"1", "PLANNER"}, {"2", "WRITER"}, {"3", "EDITOR"}};
        for (String[] def : stepDefs) {
            PipelineStep step = new PipelineStep();
            step.setRunId(savedRun.getId());
            step.setStepOrder(Integer.parseInt(def[0]));
            step.setStepType(def[1]);
            step.setStatus(PipelineStep.STATUS_PENDING);
            stepRepository.save(step);
        }

        CompletableFuture.runAsync(() -> executePipeline(savedRun.getId(), request));
        return savedRun.getId();
    }

    @Override
    public void interrupt(Long runId) {
        interruptFlags.computeIfAbsent(runId, k -> new AtomicBoolean(false)).set(true);
        log.info("流水线中断请求已登记（当前步完成本次调用后停止）：runId={}", runId);
    }

    @Override
    public void resume(Long runId) {
        PipelineRun run = requireRun(runId);
        PipelineStateMachine.requireRunTransition(run.getStatus(), PipelineRun.STATUS_RUNNING);
        run.setStatus(PipelineRun.STATUS_RUNNING);
        run.setInterruptedReason(null);
        runRepository.save(run);
        publishEvent(run);
        CompletableFuture.runAsync(() -> executePipeline(runId, null));
    }

    @Override
    public PipelineRun status(Long runId) {
        return requireRun(runId);
    }

    // ---------------- 核心编排 ----------------

    private void executePipeline(Long runId, PipelineStartRequest startRequest) {
        PipelineRun run = requireRun(runId);
        AtomicBoolean interruptFlag = interruptFlags.computeIfAbsent(runId,
                k -> new AtomicBoolean(false));
        Long manuscriptId = run.getManuscriptId();
        String keyword = startRequest != null ? startRequest.keyword() : null;
        String material = startRequest != null ? startRequest.material() : null;

        try {
            taskQueue.acquire(runId, "PIPELINE"); // 流水线算 1 个任务槽（NFR-5）

            List<PipelineStep> steps = stepRepository.findByRunIdOrderByStepOrderAsc(runId);
            for (PipelineStep step : steps) {
                // 中断检查点（步骤边界）：置标志后当前步完成后停止
                if (interruptFlag.get() && PipelineStep.STATUS_PENDING.equals(step.getStatus())) {
                    step.setStatus(PipelineStep.STATUS_INTERRUPTED);
                    stepRepository.save(step);
                    continue;
                }
                if (!PipelineStep.STATUS_PENDING.equals(step.getStatus())
                        && !PipelineStep.STATUS_INTERRUPTED.equals(step.getStatus())) {
                    continue; // DONE 跳过（G-4 恢复零重复 Token）
                }

                step.setStatus(PipelineStep.STATUS_RUNNING);
                step.setStartedAt(Instant.now());
                stepRepository.save(step);
                run.setCurrentStep(step.getStepOrder());
                runRepository.save(run);

                Instant stepStart = Instant.now();
                Long agentRunId = executeStep(run, step, keyword, material);
                step.setStatus(PipelineStep.STATUS_DONE);
                step.setAgentRunId(agentRunId);
                step.setFinishedAt(Instant.now());
                step.setDurationMs((int) Duration.between(stepStart, step.getFinishedAt()).toMillis());
                stepRepository.save(step);
            }

            if (interruptFlag.get()) {
                PipelineStateMachine.requireRunTransition(run.getStatus(),
                        PipelineRun.STATUS_INTERRUPTED);
                run.setStatus(PipelineRun.STATUS_INTERRUPTED);
                run.setInterruptedReason("用户中断");
            } else {
                PipelineStateMachine.requireRunTransition(run.getStatus(), PipelineRun.STATUS_DONE);
                run.setStatus(PipelineRun.STATUS_DONE);
            }
            runRepository.save(run);
            publishEvent(run);
            log.info("流水线结束：runId={} status={}", runId, run.getStatus());
        } catch (Exception e) {
            PipelineRun failedRun = requireRun(runId);
            PipelineStateMachine.requireRunTransition(failedRun.getStatus(),
                    PipelineRun.STATUS_FAILED);
            failedRun.setStatus(PipelineRun.STATUS_FAILED);
            failedRun.setInterruptedReason(e.getMessage() == null
                    ? e.getClass().getSimpleName() : e.getMessage());
            runRepository.save(failedRun);
            publishEvent(failedRun);
            log.error("流水线失败：runId={} {}", runId, e.getMessage());
        } finally {
            interruptFlags.remove(runId);
            taskQueue.release();
        }
    }

    /** 单步执行（产物传递：上一步产物自动作为下一步输入，G-3） */
    private Long executeStep(PipelineRun run, PipelineStep step,
                             String keyword, String material) {
        Long runId = run.getId();
        return switch (step.getStepType()) {
            case "PLANNER" -> {
                String instruction = (keyword == null ? "技术内容" : keyword)
                        + (material != null && !material.isBlank()
                        ? "；热点素材：" + material : "");
                var result = executor.executeRun(new AbstractAgentExecutor.AgentRunRequest(
                        "PLANNER", instruction, null));
                var drafts = plannerAgentExecutor.parseTopics(result.content());
                var saved = plannerAgentExecutor.saveAgentTopics(drafts, result.runId());
                // 采纳第一条选题建稿（写手输入）
                if (!saved.isEmpty() && run.getManuscriptId() == null) {
                    var adopted = topicService.adopt(saved.get(0).getId());
                    run.setManuscriptId(adopted.getAdoptedManuscriptId());
                    runRepository.save(run);
                }
                yield result.runId();
            }
            case "WRITER" -> {
                Long manuscriptId = requireManuscript(run);
                var result = writerAgentExecutor.executeWriter(
                        new AbstractAgentExecutor.AgentRunRequest(
                                "WRITER", "基于选题写一条小红书技术笔记，简短", manuscriptId));
                // 写手产出后提交审稿（DRAFT → AI_REVIEWING），为 EDITOR 步骤的 B-6 流转铺垫
                manuscriptService.submitReview(manuscriptId);
                yield result.runId();
            }
            case "EDITOR" -> {
                Long manuscriptId = requireManuscript(run);
                yield editorAgentExecutor.reviewManuscript(manuscriptId).runId();
            }
            default -> throw new BusinessException(ErrorCode.PARAM_INVALID,
                    "未知步骤类型：" + step.getStepType());
        };
    }

    private Long requireManuscript(PipelineRun run) {
        if (run.getManuscriptId() == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID,
                    "流水线尚未关联稿件（前序步骤未产出）");
        }
        return run.getManuscriptId();
    }

    private PipelineRun requireRun(Long runId) {
        return runRepository.findById(runId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MANUSCRIPT_NOT_FOUND,
                        "pipeline run id=" + runId));
    }

    private void publishEvent(PipelineRun run) {
        eventPublisher.publishEvent(new AgentRunEvent(this, run.getId(),
                "PIPELINE", run.getStatus(), null, run.getInterruptedReason()));
    }
}