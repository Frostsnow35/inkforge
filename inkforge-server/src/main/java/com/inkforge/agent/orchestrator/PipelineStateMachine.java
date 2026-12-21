package com.inkforge.agent.orchestrator;

import java.util.Map;
import java.util.Set;

/**
 * 流水线状态机（任务 M4-5；状态模式第二落点——自研轻量：枚举 + 转移表 + 持久化，
 * 刻意不用 Spring StateMachine 为 M5 手写编排内核降低替换成本）。
 * 与稿件状态机（ManuscriptStateMachine）形成两种状态机形态对照学习。
 */
public final class PipelineStateMachine {

    private PipelineStateMachine() {
    }

    /** run 级合法转移 */
    private static final Map<String, Set<String>> RUN_TRANSITIONS = Map.of(
            "RUNNING", Set.of("DONE", "INTERRUPTED", "FAILED", "TERMINATED"),
            "INTERRUPTED", Set.of("RUNNING", "TERMINATED"), // resume / retry / 终止
            "DONE", Set.of("RUNNING"),                      // 重跑最后一步
            "FAILED", Set.of("RUNNING", "TERMINATED"));     // 重试 / 终止

    /** step 级合法转移 */
    private static final Map<String, Set<String>> STEP_TRANSITIONS = Map.of(
            "PENDING", Set.of("RUNNING", "SKIPPED"),
            "RUNNING", Set.of("DONE", "FAILED", "INTERRUPTED"),
            "DONE", Set.of("PENDING"),                // 重跑该步
            "INTERRUPTED", Set.of("PENDING", "RUNNING"), // 恢复：未 DONE 步骤重跑
            "FAILED", Set.of("RUNNING"));

    public static boolean canTransitionRun(String from, String to) {
        return RUN_TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    public static void requireRunTransition(String from, String to) {
        if (!canTransitionRun(from, to)) {
            throw new IllegalStateException("流水线状态流转非法：" + from + " → " + to);
        }
    }

    public static boolean canTransitionStep(String from, String to) {
        return STEP_TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }
}