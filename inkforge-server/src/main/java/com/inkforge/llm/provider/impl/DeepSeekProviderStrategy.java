package com.inkforge.llm.provider.impl;

import com.inkforge.llm.embedding.EmbeddingProvider;
import com.inkforge.llm.provider.AbstractOpenAiCompatibleStrategy;
import com.inkforge.llm.provider.LlmProviderSettings;
import org.springframework.stereotype.Component;

/**
 * DeepSeek 策略（OpenAI 兼容端点：https://api.deepseek.com）。
 *
 * <p>注意：DeepSeek 无 Embedding 端点——{@link #buildEmbeddingProvider}
 * 返回 null（设计 6.4 的"不支持语义"），调用方判空并提示用户切换
 * 支持向量化的提供商（如智谱）。
 */
@Component
public class DeepSeekProviderStrategy extends AbstractOpenAiCompatibleStrategy {

    public static final String TYPE = "DEEPSEEK";

    @Override
    public String providerType() {
        return TYPE;
    }

    @Override
    public EmbeddingProvider buildEmbeddingProvider(LlmProviderSettings cfg) {
        return null; // DeepSeek 不提供 Embedding API（拍板#2：接口抽象 + 判空降级）
    }
}