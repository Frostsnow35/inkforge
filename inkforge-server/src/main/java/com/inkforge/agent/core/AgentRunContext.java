package com.inkforge.agent.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Agent 运行上下文（M1-6 建、M3-4 扩展）：工具与 Advisor 经 ThreadLocal
 * 获取当前 run 信息与风格上下文。
 *
 * <ul>
 *   <li>runId：工具落 TOOL_RESULT 关联当前 run（M2-2）；</li>
 *   <li>styleEnabled：稿件级风格增强开关（C-4，null = 默认启用）；</li>
 *   <li>styleContext：风格检索命中的片段文本（null = 未命中/关闭），由
 *       StyleContextService 写入、ChatClientFactory 装配与 StyleMatchRule 读取；</li>
 *   <li>notices：C-7 空态提示收集（NO_STYLE 等），由流式端点转为 NOTICE 帧下发。</li>
 * </ul>
 * 由 AbstractAgentExecutor / EditorAgentExecutor set/clear。
 */
public final class AgentRunContext {

    private static final ThreadLocal<Long> CURRENT_RUN_ID = new ThreadLocal<>();
    private static final ThreadLocal<Long> CURRENT_SESSION_ID = new ThreadLocal<>();
    private static final ThreadLocal<Boolean> STYLE_ENABLED = new ThreadLocal<>();
    private static final ThreadLocal<String> STYLE_CONTEXT = new ThreadLocal<>();
    private static final ThreadLocal<List<String>> NOTICES = ThreadLocal.withInitial(ArrayList::new);

    private AgentRunContext() {
    }

    public static void setRunId(Long runId) {
        CURRENT_RUN_ID.set(runId);
    }

    public static Long currentRunId() {
        return CURRENT_RUN_ID.get();
    }

    /** 改稿会话场景（M4-3）：当前会话 ID（MemoryWindowAdvisor 注入依据） */
    public static void setSessionId(Long sessionId) {
        CURRENT_SESSION_ID.set(sessionId);
    }

    public static Long currentSessionId() {
        return CURRENT_SESSION_ID.get();
    }

    public static void setStyleEnabled(Boolean enabled) {
        STYLE_ENABLED.set(enabled);
    }

    /** null = 未显式设置（默认启用，C-4 开关关闭时为 false） */
    public static Boolean styleEnabled() {
        return STYLE_ENABLED.get();
    }

    public static void setStyleContext(String context) {
        STYLE_CONTEXT.set(context);
    }

    /** null = 未命中或风格增强关闭 */
    public static String styleContext() {
        return STYLE_CONTEXT.get();
    }

    public static void addNotice(String kind) {
        NOTICES.get().add(kind);
    }

    /** 取走全部提示（取后清空） */
    public static List<String> drainNotices() {
        List<String> notices = new ArrayList<>(NOTICES.get());
        NOTICES.get().clear();
        return notices;
    }

    public static void clear() {
        CURRENT_RUN_ID.remove();
        CURRENT_SESSION_ID.remove();
        STYLE_ENABLED.remove();
        STYLE_CONTEXT.remove();
        NOTICES.remove();
    }
}