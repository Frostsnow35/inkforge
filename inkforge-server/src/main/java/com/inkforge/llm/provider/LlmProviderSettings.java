package com.inkforge.llm.provider;

import java.util.List;

/**
 * Provider 配置载体（策略接口的输入，M0-6 契约层）。
 *
 * <p>命名说明：避免与 M0-7 的 JPA 实体 LlmProviderConfig（t_llm_provider_config）
 * 混淆，本类为纯值对象；M0-7 由实体转换而来（Key 经 SecurityKeyManager 解密后填充）。
 *
 * @param type           提供商类型（DEEPSEEK / ZHIPU / DASHSCOPE）
 * @param baseUrl        OpenAI 兼容端点基地址（如 https://api.deepseek.com）
 * @param apiKey         API Key 明文（仅内存流转，不落日志——NFR-7）
 * @param models         可用 Chat 模型清单
 * @param embeddingModel Embedding 模型名（如 embedding-3 / text-embedding-v3）
 */
public record LlmProviderSettings(
        String type,
        String baseUrl,
        String apiKey,
        List<String> models,
        String embeddingModel) {

    public LlmProviderSettings {
        if (models == null) {
            models = List.of();
        }
    }

    /** 首个可用 Chat 模型（连通性测试等轻量场景使用） */
    public String firstChatModel() {
        return models.isEmpty() ? null : models.get(0);
    }
}