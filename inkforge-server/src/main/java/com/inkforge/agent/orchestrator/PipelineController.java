package com.inkforge.agent.orchestrator;

import com.inkforge.agent.orchestrator.entity.PipelineRun;
import com.inkforge.agent.orchestrator.entity.PipelineStep;
import com.inkforge.agent.orchestrator.repository.PipelineRunRepository;
import com.inkforge.agent.orchestrator.repository.PipelineStepRepository;
import com.inkforge.common.api.R;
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
 * 流水线端点（G-3~G-5，任务 M4-5/M4-6）。
 */
@RestController
@RequestMapping("/api/pipelines")
@RequiredArgsConstructor
public class PipelineController {

    private final OrchestratorPort orchestrator;
    private final PipelineRunRepository runRepository;
    private final PipelineStepRepository stepRepository;

    public record StartRequest(String keyword, String material, Long manuscriptId) {
    }

    /** 启动完整流水线（选题→写手→审稿，G-3） */
    @PostMapping("/run")
    public R<Long> start(@RequestBody StartRequest request) {
        return R.ok(orchestrator.start(new OrchestratorPort.PipelineStartRequest(
                request.keyword(), request.material(), request.manuscriptId())));
    }

    /** 中断（G-4）：当前步完成本次调用后停止 */
    @PostMapping("/{id}/interrupt")
    public R<Void> interrupt(@PathVariable Long id) {
        orchestrator.interrupt(id);
        return R.ok();
    }

    /** 恢复（G-4）：跳过 DONE 步骤，零重复 Token */
    @PostMapping("/{id}/resume")
    public R<Void> resume(@PathVariable Long id) {
        orchestrator.resume(id);
        return R.ok();
    }

    /** 历史运行列表（G-5） */
    @GetMapping
    public R<List<PipelineRun>> list() {
        return R.ok(runRepository.findAllByOrderByStartedAtDesc());
    }

    /** 运行详情（G-5）：步骤 + 耗时 + 产物链接 */
    @GetMapping("/{id}")
    public R<Map<String, Object>> detail(@PathVariable Long id) {
        PipelineRun run = orchestrator.status(id);
        List<PipelineStep> steps = stepRepository.findByRunIdOrderByStepOrderAsc(id);
        return R.ok(java.util.Map.of("run", run, "steps", steps));
    }
}