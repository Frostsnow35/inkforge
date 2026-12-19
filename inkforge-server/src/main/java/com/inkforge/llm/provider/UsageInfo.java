package com.inkforge.llm.provider;

/**
 * 统一用量结构（H-1，任务 M0-6）：各家 usage 字段适配后的规范形态。
 */
public record UsageInfo(int promptTokens, int completionTokens, int totalTokens) {

    public static UsageInfo empty() {
        return new UsageInfo(0, 0, 0);
    }
}