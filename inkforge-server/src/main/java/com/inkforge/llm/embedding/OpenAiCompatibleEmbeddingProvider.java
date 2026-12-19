package com.inkforge.llm.embedding;

import java.util.List;
import org.springframework.ai.document.MetadataMode;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.openai.api.OpenAiApi;

/**
 * EmbeddingProvider 的 OpenAI 兼容通用实现（设计 6.4）：智谱 / 通义共用，
 * 差异仅在于 base-url、路径与模型名（由各家策略类构建时传入）。
 */
public class OpenAiCompatibleEmbeddingProvider implements EmbeddingProvider {

    private final EmbeddingModel delegate;
    private final String providerType;
    private final String modelName;
    private final int dimension;

    public OpenAiCompatibleEmbeddingProvider(String baseUrl, String apiKey,
                                             String completionsPath, String embeddingsPath,
                                             String providerType, String modelName, int dimension) {
        OpenAiApi api = OpenAiApi.builder()
                .baseUrl(baseUrl)
                .apiKey(apiKey)
                .completionsPath(completionsPath)
                .embeddingsPath(embeddingsPath)
                .build();
        this.delegate = new OpenAiEmbeddingModel(
                api, MetadataMode.EMBED,
                OpenAiEmbeddingOptions.builder().model(modelName).build());
        this.providerType = providerType;
        this.modelName = modelName;
        this.dimension = dimension;
    }

    @Override
    public float[] embed(String text) {
        return callEmbedding(List.of(text)).get(0);
    }

    @Override
    public List<float[]> embedBatch(List<String> texts) {
        return callEmbedding(texts);
    }

    private List<float[]> callEmbedding(List<String> texts) {
        EmbeddingResponse response = delegate.call(new EmbeddingRequest(
                texts,
                OpenAiEmbeddingOptions.builder().model(modelName).build()));
        return response.getResults().stream()
                .map(Embedding::getOutput)
                .toList();
    }

    @Override
    public String providerType() {
        return providerType;
    }

    @Override
    public String modelName() {
        return modelName;
    }

    @Override
    public int dimension() {
        return dimension;
    }
}