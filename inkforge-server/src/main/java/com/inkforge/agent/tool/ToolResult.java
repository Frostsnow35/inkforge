package com.inkforge.agent.tool;

/**
 * 工具统一返回语义（任务 M2-2，B-9/拍板#5）：
 * available=false 时 data 为空、reason 说明原因——Agent 按提示词约定退化，
 * 工具不抛异常中断调用。后续接入第三方数据源仅替换工具实现。
 */
public record ToolResult(boolean available, String reason, String data) {

    public static ToolResult unavailable(String reason) {
        return new ToolResult(false, reason, null);
    }

    public static ToolResult ok(String data) {
        return new ToolResult(true, "ok", data);
    }
}