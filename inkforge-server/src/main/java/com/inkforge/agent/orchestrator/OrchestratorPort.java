package com.inkforge.agent.orchestrator;

import com.inkforge.agent.orchestrator.entity.PipelineRun;

/**
 * 编排器端口（任务 M4-5，设计 5.5；M5-4 HandwrittenOrchestrator 替换接缝）。
 * 四方法即对外契约：start/interrupt/resume/status。
 */
public interface OrchestratorPort {

    /** 启动完整流水线（选题→写手→审稿），返回 runId（异步执行） */
    Long start(PipelineStartRequest request);

    /** 中断（G-4）：置取消标志，当前步骤完成本次调用后停止 */
    void interrupt(Long runId);

    /** 恢复（G-4）：跳过 DONE 步骤从下一 PENDING 继续，零重复 Token */
    void resume(Long runId);

    /** 状态查询 */
    PipelineRun status(Long runId);

    /** 启动请求 */
    record PipelineStartRequest(String keyword, String material, Long manuscriptId) {
    }
}