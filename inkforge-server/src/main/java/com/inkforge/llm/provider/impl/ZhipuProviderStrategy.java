package com.inkforge.llm.provider.impl;

import com.inkforge.llm.embedding.EmbeddingProvider;
import com.inkforge.llm.embedding.OpenAiCompatibleEmbeddingProvider;
import com.inkforge.llm.provider.AbstractOpenAiCompatibleStrategy;
import com.inkforge.llm.provider.LlmProviderSettings;
import org.springframework.stereotype.Component;

/**
 * 智谱 GLM 策略（OpenAI 兼容端点：https://open.bigmodel.cn/api/paas，
 * 路径 /v4/chat/completions 与 /v4/embeddings）。
 *
 * <p>同时具备 Chat（glm-4-plus / glm-4-flash）与 Embedding（embedding-3，2048 维）能力，
 * 是 M0-6 连通验证与 EMBEDDING 档位的推荐提供商（拍板默认值）。
 */
@Component
public class ZhipuProviderStrategy extends AbstractOpenAiCompatibleStrategy {

    public static final String TYPE = "ZHIPU";
    public static final String DEFAULT_EMBEDDING_MODEL = "embedding-3";
    public static final int EMBEDDING_DIMENSION = 2048;

    @Override
    public String providerType() {
        return TYPE;
    }

    @Override
    protected String completionsPath() {
        return "/v4/chat/completions";
    }

    @Override
    protected String embeddingsPath() {
        return "/v4/embeddings";
    }

    @Override
    public EmbeddingProvider buildEmbeddingProvider(LlmProviderSettings cfg) {
        String model = cfg.embeddingModel() != null ? cfg.embeddingModel() : DEFAULT_EMBEDDING_MODEL;
        // 直 HTTP 实现（M3-3 修复）：Spring AI OpenAiEmbeddingModel 调智谱 /v4/embeddings 实测挂起
        return new com.inkforge.llm.embedding.impl.ZhipuEmbeddingProvider(
                cfg.baseUrl(), cfg.apiKey(), model);
    }
}