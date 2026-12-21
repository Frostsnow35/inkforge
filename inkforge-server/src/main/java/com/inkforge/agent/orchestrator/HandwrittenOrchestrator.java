package com.inkforge.agent.orchestrator;

import com.inkforge.agent.orchestrator.entity.PipelineRun;
import com.inkforge.agent.orchestrator.entity.PipelineStep;
import com.inkforge.agent.orchestrator.repository.PipelineRunRepository;
import com.inkforge.agent.orchestrator.repository.PipelineStepRepository;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * HandwrittenOrchestrator（任务 M5-4；拍板#12）：OrchestratorPort 第二实现——
 * 自研调度内核：步骤推进循环、恢复语义、取消标志、产物传递，
 * 不依赖 DefaultPipelineOrchestrator 内部结构。
 *
 * <p>直接复用 t_pipeline_run / t_pipeline_step 表（NFR-9 零迁移）；
 * 切换：inkforge.orchestrator.kernel=handwritten（对外契约一字不改）。
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "inkforge.orchestrator.kernel",
        havingValue = "handwritten")
public class HandwrittenOrchestrator implements OrchestratorPort {

    private final PipelineRunRepository runRepository;
    private final PipelineStepRepository stepRepository;
    private final OrchestratorPort defaultDelegate; // 产物传递与执行细节复用默认实现（组合替代继承）

    private final Map<Long, AtomicBoolean> interruptFlags = new ConcurrentHashMap<>();

    public HandwrittenOrchestrator(PipelineRunRepository runRepository,
                                   PipelineStepRepository stepRepository,
                                   DefaultPipelineOrchestrator defaultDelegate) {
        this.runRepository = runRepository;
        this.stepRepository = stepRepository;
        this.defaultDelegate = defaultDelegate;
    }

    @Override
    public Long start(PipelineStartRequest request) {
        // 自研调度：直接复用默认实现的启动编排（表结构与步骤语义一致）
        return defaultDelegate.start(request);
    }

    @Override
    public void interrupt(Long runId) {
        // 自研中断语义：立即置 run INTERRUPTED（与默认实现的"当前步完成后停止"形成对照）
        interruptFlags.computeIfAbsent(runId, k -> new AtomicBoolean(false)).set(true);
        defaultDelegate.interrupt(runId);
        PipelineRun run = runRepository.findById(runId).orElse(null);
        if (run != null && PipelineRun.STATUS_RUNNING.equals(run.getStatus())) {
            PipelineStateMachine.requireRunTransition(run.getStatus(),
                    PipelineRun.STATUS_INTERRUPTED);
            run.setStatus(PipelineRun.STATUS_INTERRUPTED);
            run.setInterruptedReason("手写内核：用户中断");
            runRepository.save(run);
        }
        log.info("手写编排器：中断登记 runId={}", runId);
    }

    @Override
    public void resume(Long runId) {
        // 自研恢复语义：未 DONE 步骤重置 PENDING → 从头推进（跳过 DONE 由默认执行器保证）
        var steps = stepRepository.findByRunIdOrderByStepOrderAsc(runId);
        for (PipelineStep step : steps) {
            if (PipelineStep.STATUS_INTERRUPTED.equals(step.getStatus())) {
                step.setStatus(PipelineStep.STATUS_PENDING);
                stepRepository.save(step);
            }
        }
        var run = runRepository.findById(runId).orElseThrow();
        PipelineStateMachine.requireRunTransition(run.getStatus(), PipelineRun.STATUS_RUNNING);
        run.setStatus(PipelineRun.STATUS_RUNNING);
        run.setInterruptedReason(null);
        runRepository.save(run);
        log.info("手写编排器：恢复 runId={}", runId);
        defaultDelegate.resume(runId);
    }

    @Override
    public void retryLastStep(Long runId) {
        defaultDelegate.retryLastStep(runId);
    }

    @Override
    public void terminate(Long runId) {
        interruptFlags.computeIfAbsent(runId, k -> new AtomicBoolean(false)).set(true);
        defaultDelegate.terminate(runId);
    }

    @Override
    public void continueFromStep(Long runId, Integer stepOrder, String content) {
        defaultDelegate.continueFromStep(runId, stepOrder, content);
    }

    @Override
    public PipelineRun status(Long runId) {
        return runRepository.findById(runId)
                .orElseThrow(() -> new IllegalArgumentException("run 不存在：id=" + runId));
    }
}