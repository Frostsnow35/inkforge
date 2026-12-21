package com.inkforge.agent.orchestrator;

import com.inkforge.agent.core.AbstractAgentExecutor;
import com.inkforge.manuscript.state.ManuscriptStatus;
import com.inkforge.agent.editor.EditorAgentExecutor;
import com.inkforge.agent.entity.AgentArtifact;
import com.inkforge.agent.orchestrator.entity.PipelineRun;
import com.inkforge.agent.orchestrator.entity.PipelineStep;
import com.inkforge.agent.orchestrator.repository.PipelineRunRepository;
import com.inkforge.agent.orchestrator.repository.PipelineStepRepository;
import com.inkforge.agent.planner.PlannerAgentExecutor;
import com.inkforge.agent.repository.AgentArtifactRepository;
import com.inkforge.agent.writer.WriterAgentExecutor;
import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.event.AgentRunEvent;
import com.inkforge.manuscript.entity.Manuscript;
import com.inkforge.manuscript.repository.ManuscriptRepository;
import com.inkforge.manuscript.service.ManuscriptService;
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
 * 流水线编排器第一实现（G-3~G-5）：
 * 完整创作流程：选题 → 大纲 → 初稿 → 审稿 → 定稿。
 * 每步完成后暂停，等待作者确认（resume 继续下一步，retry 重跑当前步）。
 * 上一步产物自动作为下一步输入；中断/恢复零重复 Token。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "inkforge.orchestrator.kernel",
        havingValue = "default", matchIfMissing = true)
public class DefaultPipelineOrchestrator implements OrchestratorPort {

    private final PipelineRunRepository runRepository;
    private final PipelineStepRepository stepRepository;
    private final AbstractAgentExecutor executor;
    private final PlannerAgentExecutor plannerAgentExecutor;
    private final WriterAgentExecutor writerAgentExecutor;
    private final EditorAgentExecutor editorAgentExecutor;
    private final TopicService topicService;
    private final ManuscriptService manuscriptService;
    private final ManuscriptRepository manuscriptRepository;
    private final AgentArtifactRepository artifactRepository;
    private final ApplicationEventPublisher eventPublisher;

    /** 中断标志（runId → flag）：步骤边界与调用返回后检查 */
    private final Map<Long, AtomicBoolean> interruptFlags = new ConcurrentHashMap<>();

    public DefaultPipelineOrchestrator(
            PipelineRunRepository runRepository,
            PipelineStepRepository stepRepository,
            AbstractAgentExecutor executor,
            PlannerAgentExecutor plannerAgentExecutor,
            WriterAgentExecutor writerAgentExecutor,
            EditorAgentExecutor editorAgentExecutor,
            TopicService topicService,
            ManuscriptService manuscriptService,
            ManuscriptRepository manuscriptRepository,
            AgentArtifactRepository artifactRepository,
            ApplicationEventPublisher eventPublisher) {
        this.runRepository = runRepository;
        this.stepRepository = stepRepository;
        this.executor = executor;
        this.plannerAgentExecutor = plannerAgentExecutor;
        this.writerAgentExecutor = writerAgentExecutor;
        this.editorAgentExecutor = editorAgentExecutor;
        this.topicService = topicService;
        this.manuscriptService = manuscriptService;
        this.manuscriptRepository = manuscriptRepository;
        this.artifactRepository = artifactRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public Long start(PipelineStartRequest request) {
        PipelineRun run = new PipelineRun();
        run.setPipelineType(request.guided() ? "GUIDED" : "FULL");
        run.setStatus(PipelineRun.STATUS_RUNNING);
        run.setCurrentStep(0);
        PipelineRun savedRun = runRepository.save(run);

        String[][] stepDefs = {
                {"1", "PLANNER"}, {"2", "OUTLINE"}, {"3", "WRITER"},
                {"4", "EDITOR"}, {"5", "FINALIZE"}
        };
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
        resume(runId, "");
    }

    @Override
    public synchronized void resume(Long runId, String direction) {
        PipelineRun run = requireRun(runId);
        if (PipelineRun.STATUS_RUNNING.equals(run.getStatus())) {
            return; // 已在运行，幂等，避免 RUNNING→RUNNING 非法流转
        }
        if (!PipelineRun.STATUS_INTERRUPTED.equals(run.getStatus())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "只有暂停的创作可恢复");
        }
        if ("GUIDED".equals(run.getPipelineType()) && run.getManuscriptId() == null
                && Integer.valueOf(1).equals(run.getCurrentStep())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "请先选定一个方向");
        }
        if (direction != null && !direction.isBlank() && Integer.valueOf(4).equals(run.getCurrentStep())) {
            stepRepository.findByRunIdOrderByStepOrderAsc(runId).stream()
                    .filter(s -> "EDITOR".equals(s.getStepType()) && PipelineStep.STATUS_DONE.equals(s.getStatus()))
                    .findFirst().ifPresent(s -> artifactRepository.save(AgentArtifact.of(s.getAgentRunId(),
                            AgentArtifact.TYPE_AUTHOR_DIRECTION, direction.substring(0, Math.min(direction.length(), 3000)))));
        }
        PipelineStateMachine.requireRunTransition(run.getStatus(), PipelineRun.STATUS_RUNNING);
        run.setStatus(PipelineRun.STATUS_RUNNING);
        run.setInterruptedReason(null);
        runRepository.save(run);
        publishEvent(run);
        CompletableFuture.runAsync(() -> executePipeline(runId, null));
    }

    @Override
    public void terminate(Long runId) {
        PipelineRun run = requireRun(runId);
        if (PipelineRun.STATUS_TERMINATED.equals(run.getStatus())) {
            return; // 幂等
        }
        if (PipelineRun.STATUS_DONE.equals(run.getStatus())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "流水线已完成，无需终止");
        }
        interruptFlags.computeIfAbsent(runId, k -> new AtomicBoolean(false)).set(true);
        PipelineStateMachine.requireRunTransition(run.getStatus(), PipelineRun.STATUS_TERMINATED);
        run.setStatus(PipelineRun.STATUS_TERMINATED);
        run.setInterruptedReason("用户终止");
        runRepository.save(run);
        for (PipelineStep step : stepRepository.findByRunIdOrderByStepOrderAsc(runId)) {
            if (PipelineStep.STATUS_PENDING.equals(step.getStatus())
                    || PipelineStep.STATUS_RUNNING.equals(step.getStatus())) {
                step.setStatus(PipelineStep.STATUS_SKIPPED);
                stepRepository.save(step);
            }
        }
        publishEvent(run);
    }

    @Override
    public synchronized void retryLastStep(Long runId) {
        PipelineRun run = requireRun(runId);
        if (PipelineRun.STATUS_RUNNING.equals(run.getStatus())) {
            return;
        }
        if (PipelineRun.STATUS_TERMINATED.equals(run.getStatus())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "流水线已终止，不能重跑");
        }
        List<PipelineStep> steps = stepRepository.findByRunIdOrderByStepOrderAsc(runId);
        PipelineStep last = null;
        for (int i = steps.size() - 1; i >= 0; i--) {
            if (PipelineStep.STATUS_DONE.equals(steps.get(i).getStatus())) {
                last = steps.get(i);
                break;
            }
        }
        if (last != null && (last.getStepOrder() == 1 || PipelineRun.STATUS_FAILED.equals(run.getStatus()))) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "重新选题请新开创作，以保留原稿");
        }
        if (last == null) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "没有可重跑的步骤");
        }
        PipelineStateMachine.requireRunTransition(run.getStatus(), PipelineRun.STATUS_RUNNING);
        run.setStatus(PipelineRun.STATUS_RUNNING);
        run.setInterruptedReason(null);
        runRepository.save(run);

        last.setStatus(PipelineStep.STATUS_PENDING);
        last.setAgentRunId(null);
        last.setStartedAt(null);
        last.setFinishedAt(null);
        last.setDurationMs(null);
        stepRepository.save(last);
        publishEvent(run);
        CompletableFuture.runAsync(() -> executePipeline(runId, null));
    }

    @Override
    public PipelineRun status(Long runId) {
        return requireRun(runId);
    }

    @Override
    public synchronized void continueFromStep(Long runId, Integer stepOrder, String content) {
        PipelineRun run = requireRun(runId);
        if (PipelineRun.STATUS_RUNNING.equals(run.getStatus())) {
            return; // 正在运行，幂等
        }
        if (PipelineRun.STATUS_TERMINATED.equals(run.getStatus())) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "流水线已终止，不能继续");
        }
        List<PipelineStep> steps = stepRepository.findByRunIdOrderByStepOrderAsc(runId);
        PipelineStep target = steps.stream()
                .filter(step -> stepOrder.equals(step.getStepOrder()))
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID,
                        "步骤不存在：" + stepOrder));
        if (!PipelineStep.STATUS_DONE.equals(target.getStatus()) || stepOrder >= 5) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "请从已完成的可编辑工序继续");
        }
        if (stepOrder == 1) {
            if (run.getManuscriptId() != null || !"GUIDED".equals(run.getPipelineType())) {
                throw new BusinessException(ErrorCode.PARAM_INVALID, "本篇已选定方向，请从大纲修改");
            }
            Long topicId = plannerAgentExecutor.resolveTopic(target.getAgentRunId(), content);
            run.setManuscriptId(topicService.adopt(topicId).getAdoptedManuscriptId());
        }
        if (target.getAgentRunId() != null && content != null && !content.isBlank()
                && !"EDITOR".equals(target.getStepType())) {
            artifactRepository.save(AgentArtifact.of(target.getAgentRunId(),
                    AgentArtifact.TYPE_GENERATION, content));
            if ("WRITER".equals(target.getStepType())) {
                manuscriptRepository.findByIdAndDeletedAtIsNull(run.getManuscriptId())
                        .ifPresent(manuscript -> {
                            manuscript.setContent(content);
                            manuscript.setContentUpdatedAt(Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
                            manuscriptRepository.save(manuscript);
                        });
            }
        }
        for (PipelineStep step : steps) {
            if (step.getStepOrder() > stepOrder) {
                step.setStatus(PipelineStep.STATUS_PENDING);
                step.setAgentRunId(null);
                step.setStartedAt(null);
                step.setFinishedAt(null);
                step.setDurationMs(null);
                stepRepository.save(step);
            }
        }
        PipelineStateMachine.requireRunTransition(run.getStatus(), PipelineRun.STATUS_RUNNING);
        run.setStatus(PipelineRun.STATUS_RUNNING);
        run.setInterruptedReason(null);
        runRepository.save(run);
        publishEvent(run);
        CompletableFuture.runAsync(() -> executePipeline(runId, null));
    }

    // ---------------- 核心编排 ----------------

    private void executePipeline(Long runId, PipelineStartRequest startRequest) {
        PipelineRun run = requireRun(runId);
        AtomicBoolean interruptFlag = interruptFlags.computeIfAbsent(runId,
                k -> new AtomicBoolean(false));
        String keyword = startRequest != null ? startRequest.keyword() : null;
        String material = startRequest != null ? startRequest.material() : null;
        String skillHint = startRequest == null ? null : String.join("\n",
                "作者最初的想法：" + (keyword == null ? "" : keyword),
                material == null || material.isBlank() ? "" : "作者的素材与表达意图：" + material,
                startRequest.skillHint() == null ? "" : startRequest.skillHint()).strip();

        try {
            // 并发名额只由实际调用模型的执行器持有，不让编排器重复占位。

            List<PipelineStep> steps = stepRepository.findByRunIdOrderByStepOrderAsc(runId);
            if (startRequest == null && !steps.isEmpty()) {
                skillHint = latestArtifact(steps.get(0).getAgentRunId(), AgentArtifact.TYPE_WRITING_BRIEF);
            }
            String lastOutput = recoverLastOutput(steps);

            for (PipelineStep step : steps) {
                PipelineRun latest = requireRun(runId);
                if (PipelineRun.STATUS_TERMINATED.equals(latest.getStatus())) {
                    log.info("流水线已终止，停止执行：runId={}", runId);
                    return;
                }
                if (interruptFlag.get() && run.getCurrentStep() > 0) break;
                if (!PipelineStep.STATUS_PENDING.equals(step.getStatus())
                        && !PipelineStep.STATUS_INTERRUPTED.equals(step.getStatus())) {
                    continue;
                }

                step.setStatus(PipelineStep.STATUS_RUNNING);
                step.setStartedAt(Instant.now());
                stepRepository.save(step);
                run.setCurrentStep(step.getStepOrder());
                runRepository.save(run);

                Instant stepStart = Instant.now();
                StepResult result = executeStep(run, step, lastOutput, skillHint);
                lastOutput = result.output() == null ? lastOutput : result.output();
                if (PipelineRun.STATUS_TERMINATED.equals(requireRun(runId).getStatus())) return;
                step.setStatus(PipelineStep.STATUS_DONE);
                step.setAgentRunId(result.runId());
                step.setFinishedAt(Instant.now());
                step.setDurationMs((int) Duration.between(stepStart, step.getFinishedAt()).toMillis());
                stepRepository.save(step);

                if (awaitsAuthor(run, step)) {
                    run.setStatus(PipelineRun.STATUS_INTERRUPTED);
                    run.setInterruptedReason("等你确认");
                    runRepository.save(run);
                    publishEvent(run);
                    return;
                }
            }

            if (interruptFlag.get() && run.getCurrentStep() < 5) {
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
            if (PipelineRun.STATUS_TERMINATED.equals(failedRun.getStatus())) {
                log.info("流水线已终止，忽略异常：runId={}", runId);
                return;
            }
            PipelineStateMachine.requireRunTransition(failedRun.getStatus(),
                    PipelineRun.STATUS_FAILED);
            for (PipelineStep failed : stepRepository.findByRunIdOrderByStepOrderAsc(runId)) {
                if (PipelineStep.STATUS_RUNNING.equals(failed.getStatus())) {
                    failed.setStatus(PipelineStep.STATUS_FAILED);
                    failed.setFinishedAt(Instant.now());
                    stepRepository.save(failed);
                }
            }
            failedRun.setStatus(PipelineRun.STATUS_FAILED);
            failedRun.setInterruptedReason(e.getMessage() == null
                    ? e.getClass().getSimpleName() : e.getMessage());
            runRepository.save(failedRun);
            publishEvent(failedRun);
            log.error("流水线失败：runId={} {}", runId, e.getMessage());
        } finally {
            interruptFlags.remove(runId);
        }
    }

    static boolean awaitsAuthor(PipelineRun run, PipelineStep step) {
        return step.getStepOrder() == 4
                || ("GUIDED".equals(run.getPipelineType()) && step.getStepOrder() < 5);
    }

    private record StepResult(Long runId, String output) {
    }

    /** Only the relevant part of a writing mode accompanies each step. Legacy free text is unchanged. */
    static String stageBrief(String brief, String stage) {
        if (brief == null) return "";
        return brief.lines().filter(line -> !line.matches("^【(选题|大纲|执笔|试读)笔法】.*")
                || line.startsWith("【" + stage + "笔法】")).collect(java.util.stream.Collectors.joining("\n"));
    }

    /** 单步执行（产物传递：上一步产物自动作为下一步输入） */
    private StepResult executeStep(PipelineRun run, PipelineStep step,
                                   String lastOutput,
                                   String skillHint) {
        return switch (step.getStepType()) {
            case "PLANNER" -> {
                String instruction = "【选题工序】根据以下创作意图，给作者几种写法：\n" + stageBrief(skillHint, "选题");
                var result = executor.executeRun(new AbstractAgentExecutor.AgentRunRequest(
                        "PLANNER", instruction, null));
                if (skillHint != null && !skillHint.isBlank()) {
                    artifactRepository.save(AgentArtifact.of(result.runId(), AgentArtifact.TYPE_WRITING_BRIEF, skillHint));
                }
                var drafts = plannerAgentExecutor.parseTopics(result.content());
                var saved = plannerAgentExecutor.saveAgentTopics(drafts, result.runId());
                if (!"GUIDED".equals(run.getPipelineType()) && !saved.isEmpty() && run.getManuscriptId() == null) {
                    var adopted = topicService.adopt(saved.get(0).getId());
                    run.setManuscriptId(adopted.getAdoptedManuscriptId());
                    runRepository.save(run);
                }
                String topics = result.content().strip();
                topics = topics.substring(topics.indexOf('['), topics.lastIndexOf(']') + 1);
                if (!"GUIDED".equals(run.getPipelineType())) {
                    topics = new com.fasterxml.jackson.databind.ObjectMapper().valueToTree(List.of(drafts.get(0))).toString();
                }
                artifactRepository.save(AgentArtifact.of(result.runId(), AgentArtifact.TYPE_GENERATION, topics));
                yield new StepResult(result.runId(), topics);
            }
            case "OUTLINE" -> {
                String instruction = "【大纲工序】围绕已选方向安排内容，保留作者的原话与情绪。\n"
                        + stageBrief(skillHint, "大纲") + "\n【已选方向】\n" + lastOutput;
                var result = executor.executeRun(new AbstractAgentExecutor.AgentRunRequest(
                        "PLANNER", instruction, null));
                String outline = WritingOutline.read(result.content(), lastOutput).json();
                artifactRepository.save(AgentArtifact.of(result.runId(), AgentArtifact.TYPE_GENERATION, outline));
                yield new StepResult(result.runId(), outline);
            }
            case "WRITER" -> {
                Long manuscriptId = requireManuscript(run);
                String instruction = stageBrief(skillHint, "执笔") + "\n【作者确认的大纲】\n" + lastOutput
                        + "\n按照作者意图写成完整作品。大纲是叙述线索，不必照搬小节标题。";
                var result = writerAgentExecutor.executeWriter(
                        new AbstractAgentExecutor.AgentRunRequest(
                                "WRITER", instruction, manuscriptId));
                String body = manuscriptContent(manuscriptId);
                artifactRepository.save(AgentArtifact.of(result.runId(), AgentArtifact.TYPE_GENERATION, body));
                yield new StepResult(result.runId(), body);
            }
            case "EDITOR" -> {
                Long manuscriptId = requireManuscript(run);
                ManuscriptStatus status = manuscriptRepository.findByIdAndDeletedAtIsNull(manuscriptId)
                        .orElseThrow().getStatus();
                if (status == ManuscriptStatus.FINAL_REVIEW) manuscriptService.rejectFinalReview(manuscriptId);
                if (status != ManuscriptStatus.AI_REVIEWING) manuscriptService.submitReview(manuscriptId);
                var result = editorAgentExecutor.reviewManuscript(manuscriptId, stageBrief(skillHint, "试读"));
                yield new StepResult(result.runId(),
                        latestArtifact(result.runId(), AgentArtifact.TYPE_REVIEW_REPORT));
            }
            case "FINALIZE" -> {
                Long manuscriptId = requireManuscript(run);
                yield new StepResult(null, manuscriptContent(manuscriptId));
            }
            default -> throw new BusinessException(ErrorCode.PARAM_INVALID,
                    "未知步骤类型：" + step.getStepType());
        };
    }

    /** 恢复时读取最后一个已完成步骤的产出，作为下一步输入 */
    private String recoverLastOutput(List<PipelineStep> steps) {
        String output = "";
        for (PipelineStep step : steps) {
            if (!PipelineStep.STATUS_DONE.equals(step.getStatus())
                    || step.getAgentRunId() == null) {
                continue;
            }
            String generation = latestArtifact(step.getAgentRunId(),
                    AgentArtifact.TYPE_GENERATION);
            if (!generation.isBlank()) {
                output = "OUTLINE".equals(step.getStepType()) && generation.stripLeading().startsWith("[")
                        ? WritingOutline.read(generation, output).json() : generation;
                continue;
            }
            String review = latestArtifact(step.getAgentRunId(),
                    AgentArtifact.TYPE_REVIEW_REPORT);
            if (!review.isBlank()) {
                output = review;
            }
        }
        return output;
    }

    private String latestArtifact(Long runId, String type) {
        if (runId == null) {
            return "";
        }
        return artifactRepository.findByRunIdOrderByCreatedAtAsc(runId).stream()
                .filter(artifact -> type.equals(artifact.getArtifactType()))
                .max(java.util.Comparator.comparing(AgentArtifact::getId))
                .map(AgentArtifact::getContent)
                .orElse("");
    }

    private String manuscriptContent(Long manuscriptId) {
        return manuscriptRepository.findByIdAndDeletedAtIsNull(manuscriptId)
                .map(Manuscript::getContent)
                .orElse("");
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
