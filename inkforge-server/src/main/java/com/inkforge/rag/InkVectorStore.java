package com.inkforge.rag;

import java.util.List;
import java.util.Optional;

/**
 * 向量存储端口（任务 M3-2，设计 6.3；拍板#1：MySQL 自研轻量实现）。
 *
 * <p>刻意不继承 Spring AI 的 VectorStore 接口——避免绑定框架 API 面，
 * M5 手写内核替换自由（接口隔离保替换的示范）。五方法见设计 6.3。
 */
public interface InkVectorStore {

    /** 写入（或覆盖）某文档的全部分块向量 */
    void upsertChunks(List<ChunkVector> chunks);

    /**
     * 余弦相似度检索：候选载入 → 应用层逐块计算 → 降序取 TopK → minScore 过滤。
     */
    List<SearchHit> similaritySearch(float[] queryVector, int topK, double minScore);

    void deleteByDocumentId(Long documentId);

    long countByDocumentId(Long documentId);

    /** 索引指纹（provider/model/dim 三元组，11.4 维度一致性守护依据） */
    Optional<IndexMeta> getIndexMeta();

    /** 写入单元 */
    record ChunkVector(Long documentId, int seqNo, String content, float[] embedding,
                       String provider, String model, int dim) {
    }

    /** 检索命中（C-2 引用定位：chunkId + 文档 + 块序号） */
    record SearchHit(Long chunkId, Long documentId, Integer seqNo, String content,
                     double score) {
    }

    /** 索引指纹三元组（provider/model/dim，11.4） */
    record IndexMeta(String provider, String model, int dim) {
    }
}