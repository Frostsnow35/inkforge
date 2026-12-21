package com.inkforge.agent.orchestrator;

import com.inkforge.agent.entity.AgentArtifact;
import com.inkforge.agent.orchestrator.entity.PipelineRun;
import com.inkforge.agent.orchestrator.entity.PipelineStep;
import com.inkforge.agent.orchestrator.repository.PipelineRunRepository;
import com.inkforge.agent.orchestrator.repository.PipelineStepRepository;
import com.inkforge.agent.repository.AgentArtifactRepository;
import com.inkforge.common.api.R;
import com.inkforge.manuscript.entity.Manuscript;
import com.inkforge.manuscript.repository.ManuscriptRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 流水线端点：五步创作流程一次跑完，产出可回看、可编辑、可从某步继续。
 */
@RestController
@RequestMapping("/api/pipelines")
@RequiredArgsConstructor
public class PipelineController {

    private final OrchestratorPort orchestrator;
    private final PipelineRunRepository runRepository;
    private final PipelineStepRepository stepRepository;
    private final AgentArtifactRepository artifactRepository;
    private final ManuscriptRepository manuscriptRepository;
    private final ObjectMapper objectMapper;
    private final CreativeReflection reflection;

    @PostMapping("/{id}/reflection")
    public R<List<CreativeReflection.Candidate>> reflect(@PathVariable Long id) {
        return R.ok(reflection.suggest(orchestrator.status(id)));
    }

    public record StartRequest(String keyword, String material, Long manuscriptId,
                               String skillHint, boolean guided) {
    }

    public record ContinueRequest(String content) {
    }

    /** 步骤视图：原文 + 结构化产出 */
    public record StepView(Long id, Long runId, Integer stepOrder, String stepType,
                           String status, Long agentRunId, Integer durationMs,
                           String outputType, String output,
                           Map<String, Object> structured) {
    }

    /** 历史运行视图：标题、进度、耗时 */
    public record RunView(Long id, Long manuscriptId, String status, Integer currentStep,
                          String interruptedReason, Instant startedAt, Instant finishedAt,
                          String title, int doneSteps, int totalSteps, long durationMs) {
    }

    /** 启动完整创作流程（选题→大纲→初稿→审稿→定稿，一次跑完） */
    @PostMapping("/run")
    public R<Long> start(@RequestBody StartRequest request) {
        return R.ok(orchestrator.start(new OrchestratorPort.PipelineStartRequest(
                request.keyword(), request.material(), request.manuscriptId(),
                request.skillHint(), request.guided())));
    }

    /** 中断 */
    @PostMapping("/{id}/interrupt")
    public R<Void> interrupt(@PathVariable Long id) {
        orchestrator.interrupt(id);
        return R.ok();
    }

    public record ResumeRequest(String direction) {}

    /** 恢复（中断后继续） */
    @PostMapping("/{id}/resume")
    public R<Void> resume(@PathVariable Long id, @RequestBody(required = false) ResumeRequest request) {
        orchestrator.resume(id, request == null ? "" : request.direction());
        return R.ok();
    }

    /** 终止：后续步骤不再执行，不可继续 */
    @PostMapping("/{id}/terminate")
    public R<Void> terminate(@PathVariable Long id) {
        orchestrator.terminate(id);
        return R.ok();
    }

    /** 重跑最后一个已完成步骤 */
    @PostMapping("/{id}/retry")
    public R<Void> retry(@PathVariable Long id) {
        orchestrator.retryLastStep(id);
        return R.ok();
    }

    /** 保存某步编辑内容，并从下一步继续生成 */
    @PostMapping("/{id}/steps/{stepOrder}/continue")
    public R<Void> continueFrom(@PathVariable Long id, @PathVariable Integer stepOrder,
                                @RequestBody ContinueRequest request) {
        orchestrator.continueFromStep(id, stepOrder, request.content());
        return R.ok();
    }

    /** 历史运行列表：带标题、进度与耗时 */
    @GetMapping
    public R<List<RunView>> list() {
        List<RunView> views = runRepository.findAllByOrderByStartedAtDesc().stream()
                .map(this::toRunView)
                .toList();
        return R.ok(views);
    }

    private RunView toRunView(PipelineRun run) {
        List<PipelineStep> steps = stepRepository.findByRunIdOrderByStepOrderAsc(run.getId());
        int doneSteps = (int) steps.stream()
                .filter(step -> PipelineStep.STATUS_DONE.equals(step.getStatus()))
                .count();
        String title = "";
        if (run.getManuscriptId() != null) {
            title = manuscriptRepository.findByIdAndDeletedAtIsNull(run.getManuscriptId())
                    .map(Manuscript::getTitle)
                    .orElse("");
        }
        if (title.isBlank()) {
            for (PipelineStep step : steps) {
                if (!"PLANNER".equals(step.getStepType()) || step.getAgentRunId() == null) {
                    continue;
                }
                AgentArtifact artifact = latestArtifact(step.getAgentRunId(),
                        AgentArtifact.TYPE_GENERATION);
                if (artifact == null) {
                    break;
                }
                Object topics = parseStructured("PLANNER", artifact.getContent()).get("topics");
                if (topics instanceof List<?> list && !list.isEmpty()
                        && list.get(0) instanceof Map<?, ?> first && first.get("name") != null) {
                    title = String.valueOf(first.get("name"));
                }
                break;
            }
        }
        long durationMs = 0;
        if (run.getStartedAt() != null) {
            Instant end = run.getFinishedAt() != null ? run.getFinishedAt() : Instant.now();
            durationMs = Duration.between(run.getStartedAt(), end).toMillis();
        }
        return new RunView(run.getId(), run.getManuscriptId(), run.getStatus(),
                run.getCurrentStep(), run.getInterruptedReason(), run.getStartedAt(),
                run.getFinishedAt(), title.isBlank() ? "未命名创作" : title,
                doneSteps, steps.size(), durationMs);
    }

    /** 运行详情：步骤 + 原文 + 结构化产出 */
    @GetMapping("/{id}")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        PipelineRun run = orchestrator.status(id);
        List<PipelineStep> steps = stepRepository.findByRunIdOrderByStepOrderAsc(id);
        List<StepView> views = steps.stream().map(step -> {
            AgentArtifact generation = step.getAgentRunId() == null ? null
                    : latestArtifact(step.getAgentRunId(), AgentArtifact.TYPE_GENERATION);
            AgentArtifact review = step.getAgentRunId() == null ? null
                    : latestArtifact(step.getAgentRunId(), AgentArtifact.TYPE_REVIEW_REPORT);
            AgentArtifact chosen = "EDITOR".equals(step.getStepType()) ? review : generation;
            String output = chosen == null ? null : chosen.getContent();
            if (output == null && "FINALIZE".equals(step.getStepType())
                    && PipelineStep.STATUS_DONE.equals(step.getStatus())
                    && run.getManuscriptId() != null) {
                output = manuscriptRepository.findByIdAndDeletedAtIsNull(run.getManuscriptId())
                        .map(Manuscript::getContent)
                        .orElse(null);
            }
            if ("OUTLINE".equals(step.getStepType()) && output != null) {
                output = WritingOutline.read(output, null).json();
            }
            return new StepView(step.getId(), step.getRunId(), step.getStepOrder(),
                    step.getStepType(), step.getStatus(), step.getAgentRunId(),
                    step.getDurationMs(),
                    chosen == null ? null : chosen.getArtifactType(),
                    output,
                    parseStructured(step.getStepType(), output));
        }).toList();
        String brief = steps.stream().filter(s -> "PLANNER".equals(s.getStepType()))
                .map(PipelineStep::getAgentRunId).filter(java.util.Objects::nonNull)
                .map(idOfAgent -> latestArtifact(idOfAgent, AgentArtifact.TYPE_WRITING_BRIEF))
                .filter(java.util.Objects::nonNull).map(AgentArtifact::getContent).findFirst().orElse("");
        return R.ok(Map.of("run", run, "steps", views, "brief", brief));
    }

    private AgentArtifact latestArtifact(Long runId, String type) {
        return artifactRepository.findByRunIdOrderByCreatedAtAsc(runId).stream()
                .filter(artifact -> type.equals(artifact.getArtifactType()))
                .max(java.util.Comparator.comparing(AgentArtifact::getId))
                .orElse(null);
    }

    /** 把每步原始产出解析成前端可渲染的结构 */
    @SuppressWarnings("unchecked")
    private Map<String, Object> parseStructured(String stepType, String output) {
        if (output == null || output.isBlank()) {
            return Map.of();
        }
        try {
            return switch (stepType) {
                case "PLANNER" -> Map.of("topics", objectMapper.readValue(output, List.class));
                case "OUTLINE", "EDITOR" -> {
                    Object parsed = objectMapper.readValue(output, Object.class);
                    yield parsed instanceof Map ? (Map<String, Object>) parsed
                            : Map.of("text", output);
                }
                default -> Map.of("text", output);
            };
        } catch (Exception e) {
            return Map.of("text", output);
        }
    }
}