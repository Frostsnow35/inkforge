package com.inkforge.agent.core;

/**
 * Agent 执行结果（任务 M1-6）。
 *
 * @param content        模型产出文本（同步骨架路径）
 * @param runId          运行记录 ID
 * @param retryCount     实际重试次数（F-5：第 3 次成功 → 2）
 * @param degradedFrom   降级标注：主 Provider 名（拍板#8；未降级为 null）
 * @param usedProvider   实际使用的 Provider 名（主或备用）
 */
public record AgentResult(String content, Long runId, int retryCount,
                          String degradedFrom, String usedProvider) {
}