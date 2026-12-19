package com.inkforge.common.api;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 业务错误码（设计 4.1 分段约定）：
 * <ul>
 *   <li>A 域（稿件）1xxx</li>
 *   <li>B~G 域（流水线/风格库/记忆等）2xxx</li>
 *   <li>F 域（LLM Provider）3xxx</li>
 *   <li>系统与配置 4xxx</li>
 * </ul>
 * 各域错误码随对应里程碑任务补充。
 */
@Getter
@AllArgsConstructor
public enum ErrorCode {

    // ---------- A 域（稿件）1xxx ----------
    MANUSCRIPT_NOT_FOUND(10000, "稿件不存在"),
    STATUS_TRANSITION_ILLEGAL(10001, "稿件状态流转非法"),
    MANUSCRIPT_DELETED(10002, "稿件已在回收站"),
    CONTENT_SAVE_CONFLICT(10003, "内容保存冲突"),
    VERSION_NOT_FOUND(10004, "稿件版本不存在"),

    // ---------- B~G 域（流水线/Agent 等）2xxx ----------
    AGENT_SLOT_BUSY(20000, "Agent 任务槽已满"),
    LLM_CALL_FAILED(20001, "LLM 调用失败"),
    AGENT_RUN_NOT_FOUND(20002, "Agent 运行记录不存在"),
    REVIEW_REPORT_NOT_FOUND(20003, "审稿报告不存在"),
    TOPIC_NOT_FOUND(20004, "选题不存在"),

    // ---------- F 域（LLM Provider）3xxx ----------
    PROVIDER_NOT_FOUND(30000, "Provider 不存在"),
    PROVIDER_IN_USE(30001, "Provider 被模型分级引用，不可删除"),
    PROVIDER_TYPE_UNKNOWN(30002, "未知的 Provider 类型"),
    MODEL_CONFIG_NOT_FOUND(30003, "模型分级档位不存在"),
    API_KEY_REQUIRED(30004, "API Key 不能为空"),

    // ---------- 系统与配置（4xxx） ----------
    SYSTEM_ERROR(40000, "系统内部错误"),
    PARAM_INVALID(40001, "参数校验失败"),
    CONFIG_MISSING(40002, "配置缺失"),
    NOT_FOUND(40003, "资源不存在");

    private final int code;

    private final String message;
}