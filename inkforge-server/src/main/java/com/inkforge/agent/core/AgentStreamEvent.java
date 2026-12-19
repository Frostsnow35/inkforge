package com.inkforge.agent.core;

import java.util.Map;

/**
 * Agent 流式事件帧（任务 M1-7，设计 4.3 全集）：
 * <ul>
 *   <li>STAGE：THINKING / GENERATING / DONE（阶段推进）</li>
 *   <li>DELTA：{paragraph, text} 按段落分片增量（段落索引全局统一，拍板#6）</li>
 *   <li>REVIEW_ITEM：编辑部审稿条目（M2 后启用）</li>
 *   <li>NOTICE：DEGRADED / FROM_CACHE / NO_STYLE / NO_HOT（降级与空态提示）</li>
 *   <li>DONE：{runId, versionNo, usage}</li>
 *   <li>ERROR：{code, msg, retryable}（前端据此渲染重试按钮）</li>
 * </ul>
 */
public record AgentStreamEvent(String event, Map<String, Object> data) {

    public static final String STAGE = "STAGE";
    public static final String DELTA = "DELTA";
    public static final String REVIEW_ITEM = "REVIEW_ITEM";
    public static final String NOTICE = "NOTICE";
    public static final String DONE = "DONE";
    public static final String ERROR = "ERROR";

    public static AgentStreamEvent stage(String stage) {
        return new AgentStreamEvent(STAGE, Map.of("stage", stage));
    }

    public static AgentStreamEvent delta(int paragraph, String text) {
        return new AgentStreamEvent(DELTA, Map.of("paragraph", paragraph, "text", text));
    }

    public static AgentStreamEvent notice(String kind) {
        return new AgentStreamEvent(NOTICE, Map.of("kind", kind));
    }

    public static AgentStreamEvent reviewItem(String ruleId, String conclusion,
                                              String problem, String location, String suggestion) {
        return new AgentStreamEvent(REVIEW_ITEM, Map.of(
                "ruleId", ruleId,
                "conclusion", conclusion,
                "problem", problem == null ? "" : problem,
                "location", location == null ? "-" : location,
                "suggestion", suggestion == null ? "-" : suggestion));
    }

    public static AgentStreamEvent done(Long runId, Long versionNo,
                                        Map<String, Object> usage) {
        return new AgentStreamEvent(DONE, Map.of(
                "runId", runId,
                "versionNo", versionNo == null ? "" : versionNo,
                "usage", usage == null ? Map.of() : usage));
    }

    public static AgentStreamEvent error(String code, String msg, boolean retryable) {
        return new AgentStreamEvent(ERROR, Map.of(
                "code", code, "msg", msg == null ? "" : msg, "retryable", retryable));
    }
}