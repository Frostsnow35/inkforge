package com.inkforge.llm.provider.impl;

import com.inkforge.llm.embedding.EmbeddingProvider;
import com.inkforge.llm.embedding.OpenAiCompatibleEmbeddingProvider;
import com.inkforge.llm.provider.AbstractOpenAiCompatibleStrategy;
import com.inkforge.llm.provider.LlmProviderSettings;
import org.springframework.stereotype.Component;

/**
 * 通义千问 DashScope 策略（OpenAI 兼容模式端点：
 * https://dashscope.aliyuncs.com/compatible-mode，路径 /v1/chat/completions 与 /v1/embeddings）。
 */
@Component
public class DashScopeProviderStrategy extends AbstractOpenAiCompatibleStrategy {

    public static final String TYPE = "DASHSCOPE";
    public static final String DEFAULT_EMBEDDING_MODEL = "text-embedding-v3";
    public static final int EMBEDDING_DIMENSION = 1024;

    @Override
    public String providerType() {
        return TYPE;
    }

    @Override
    public EmbeddingProvider buildEmbeddingProvider(LlmProviderSettings cfg) {
        String model = cfg.embeddingModel() != null ? cfg.embeddingModel() : DEFAULT_EMBEDDING_MODEL;
        return new OpenAiCompatibleEmbeddingProvider(
                cfg.baseUrl(), cfg.apiKey(), completionsPath(), embeddingsPath(),
                TYPE, model, EMBEDDING_DIMENSION);
    }
}