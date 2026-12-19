package com.inkforge.agent.controller;

import com.inkforge.agent.core.AbstractAgentExecutor;
import com.inkforge.agent.core.AgentResult;
import com.inkforge.agent.core.AgentTaskQueue;
import com.inkforge.agent.entity.AgentArtifact;
import com.inkforge.agent.entity.AgentRun;
import com.inkforge.agent.repository.AgentArtifactRepository;
import com.inkforge.agent.repository.AgentRunRepository;
import com.inkforge.agent.writer.WriterAgentExecutor;
import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.common.api.R;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Agent 端点（G-2，任务 M1-6/M1-14）：
 * POST /{taskType}/run 为同步骨架路径（M1-7 起补 SSE 流式端点）；
 * writer/execute 与 writer/apply 为写手链路（生成落稿双通道）；
 * queue/runs/artifacts 为任务槽与运行记录回看。
 */
@RestController
@RequestMapping("/api/agents")
@RequiredArgsConstructor
public class AgentController {

    private final AbstractAgentExecutor executor;
    private final AgentTaskQueue taskQueue;
    private final AgentRunRepository runRepository;
    private final AgentArtifactRepository artifactRepository;
    private final WriterAgentExecutor writerAgentExecutor;
    private final com.inkforge.agent.planner.PlannerAgentExecutor plannerAgentExecutor;

    public record RunRequest(String instruction, Long manuscriptId) {
    }

    /** 写手同步完整执行（任务 M1-8/M1-14）：生成 → 解析自检 → 写稿件 + AI_GENERATE 版本 */
    @PostMapping("/writer/execute")
    public R<WriterAgentExecutor.WriterResult> writerExecute(
            @RequestBody RunRequest request) {
        return R.ok(writerAgentExecutor.executeWriter(new AbstractAgentExecutor.AgentRunRequest(
                "WRITER", request.instruction(), request.manuscriptId())));
    }

    /** 流式产出落稿（任务 M1-14）：前端聚合文本 → 解析 → 写稿件，不重复调用 LLM */
    @PostMapping("/writer/apply")
    public R<WriterAgentExecutor.WriterResult> writerApply(
            @RequestBody Map<String, Object> body) {
        Long manuscriptId = ((Number) body.get("manuscriptId")).longValue();
        Object content = body.get("content");
        return R.ok(writerAgentExecutor.applyContent(manuscriptId,
                content == null ? "" : String.valueOf(content)));
    }

    /** 选题批量落库（任务 M2-3）：前端逐条确认后保存，source=AGENT + run 溯源 */
    @PostMapping("/planner/save")
    public R<List<com.inkforge.topic.entity.Topic>> plannerSave(
            @RequestBody Map<String, Object> body) {
        Long runId = ((Number) body.get("runId")).longValue();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> topics = (List<Map<String, Object>>) body.get("topics");
        List<com.inkforge.agent.planner.PlannerAgentExecutor.TopicDraft> drafts =
                topics.stream().map(t -> new com.inkforge.agent.planner.PlannerAgentExecutor.TopicDraft(
                        String.valueOf(t.get("name")),
                        t.get("targetAudience") == null ? null : String.valueOf(t.get("targetAudience")),
                        t.get("angle") == null ? null : String.valueOf(t.get("angle")),
                        t.get("differentiation") == null ? null : String.valueOf(t.get("differentiation"))))
                        .toList();
        return R.ok(plannerAgentExecutor.saveAgentTopics(drafts, runId));
    }

    /** 同步执行（M1-6 骨架路径；M1-7 起流式端点为正式入口） */
    @PostMapping("/{taskType}/run")
    public R<AgentResult> run(
            @PathVariable String taskType, @RequestBody RunRequest request) {
        return R.ok(executor.executeRun(new AbstractAgentExecutor.AgentRunRequest(
                taskType, request.instruction(), request.manuscriptId())));
    }

    /** 任务槽排队快照（NFR-5 queue-visible） */
    @GetMapping("/queue")
    public R<List<AgentTaskQueue.Entry>> queue() {
        return R.ok(taskQueue.snapshot());
    }

    /** 运行记录回看（G-2）：可按稿件过滤 */
    @GetMapping("/runs")
    public R<List<AgentRun>> runs(@RequestParam(required = false) Long manuscriptId) {
        return R.ok(manuscriptId == null
                ? runRepository.findAll()
                : runRepository.findByManuscriptIdOrderByStartedAtDesc(manuscriptId));
    }

    /** 运行产物回看（G-2/B-10）：INSTRUCTION 快照 / GENERATION 等 */
    @GetMapping("/runs/{id}/artifacts")
    public R<List<AgentArtifact>> artifacts(@PathVariable Long id) {
        if (!runRepository.existsById(id)) {
            throw new BusinessException(ErrorCode.AGENT_RUN_NOT_FOUND, "id=" + id);
        }
        return R.ok(artifactRepository.findByRunIdOrderByCreatedAtAsc(id));
    }
}