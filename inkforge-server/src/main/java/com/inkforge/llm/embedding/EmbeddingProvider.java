package com.inkforge.llm.embedding;

import java.util.List;

/**
 * Embedding 抽象（设计 6.4，任务 M0-6；拍板#2：Provider 的 Embedding API + 接口抽象）。
 *
 * <p>实现：OpenAI 兼容通用实现（智谱 / 通义共用）；DeepSeek 无 Embedding 端点
 * （其策略返回 null，见 LlmProviderStrategy#buildEmbeddingProvider）。
 * 维度一致性守护（provider/model/dim 三元组）由 M3 的 t_style_chunk 写入与检索前校验落实。
 */
public interface EmbeddingProvider {

    /** 单文本向量化 */
    float[] embed(String text);

    /** 批量向量化（风格文档分块入库场景，C-2） */
    List<float[]> embedBatch(List<String> texts);

    /** 提供商类型（与 t_style_chunk.embedding_provider 对应） */
    String providerType();

    /** Embedding 模型名（与 t_style_chunk.embedding_model 对应） */
    String modelName();

    /** 向量维度（与 t_style_chunk.embedding_dim 对应；检索前一致性校验依据） */
    int dimension();
}