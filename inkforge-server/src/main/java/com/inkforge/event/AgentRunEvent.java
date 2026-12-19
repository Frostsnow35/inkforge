package com.inkforge.event;

import java.util.Map;

/**
 * Agent 运行事件（任务 M1-6）：RUNNING/DONE/FAILED/降级等状态变化 →
 * UiEventBridge 基类监听自动转发 SSE（前端订阅 type=AGENT_RUN 或 *）。
 */
public class AgentRunEvent extends InkForgeEvent {

    public static final String TYPE = "AGENT_RUN";

    public AgentRunEvent(Object source, Long runId, String taskType, String status,
                         String degradedFrom, String errorMsg) {
        super(source, TYPE, Map.of(
                "runId", runId,
                "taskType", taskType,
                "status", status,
                "degradedFrom", degradedFrom == null ? "" : degradedFrom,
                "errorMsg", errorMsg == null ? "" : errorMsg));
    }
}