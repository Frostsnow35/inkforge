package com.inkforge.event;

import java.util.Map;

/**
 * 风格文档处理事件（任务 M3-3，C-3）：上传/重处理的管道进度与结果 →
 * UiEventBridge 基类监听自动转发 SSE（前端徽标实时变化；GET /{id}/status 轮询兜底）。
 * 事件驱动解耦同 M1-5 决策：不建专门 Listener，UiEventBridge 基类监听已覆盖。
 */
public class StyleDocProcessEvent extends InkForgeEvent {

    public static final String TYPE = "STYLE_DOC";

    public StyleDocProcessEvent(Object source, Long documentId, String status,
                                Integer chunkCount, String failReason) {
        super(source, TYPE, Map.of(
                "documentId", documentId,
                "status", status,
                "chunkCount", chunkCount == null ? 0 : chunkCount,
                "failReason", failReason == null ? "" : failReason));
    }
}