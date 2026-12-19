package com.inkforge.rag.impl;

import com.inkforge.rag.InkVectorStore;
import com.inkforge.stylelib.entity.StyleChunk;
import com.inkforge.stylelib.repository.StyleChunkRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * MySQL 自研轻量向量存储（任务 M3-2，拍板#1；设计 11.1 性能边界）：
 * 候选载入 → 应用层逐块余弦相似度 → 降序取 TopK → minScore 过滤。
 * 单机数据量小（2000 块 × 1024 维 ≈ 5~20ms），性能边界内无需独立向量库。
 */
@Component
@RequiredArgsConstructor
public class MySqlVectorStore implements InkVectorStore {

    private final StyleChunkRepository chunkRepository;

    @Override
    public void upsertChunks(List<ChunkVector> chunks) {
        // 语义：调用方（管道）已保证按文档全量重建——此处仅追加，
        // 重建前由管道调用 deleteByDocumentId 清旧块。
        for (ChunkVector chunk : chunks) {
            StyleChunk entity = new StyleChunk();
            entity.setDocumentId(chunk.documentId());
            entity.setSeqNo(chunk.seqNo());
            entity.setContent(chunk.content());
            entity.setEmbedding(chunk.embedding());
            entity.setEmbeddingDim(chunk.dim());
            entity.setEmbeddingProvider(chunk.provider());
            entity.setEmbeddingModel(chunk.model());
            chunkRepository.save(entity);
        }
    }

    @Override
    public List<SearchHit> similaritySearch(float[] queryVector, int topK, double minScore) {
        List<StyleChunk> candidates = chunkRepository.findAll();
        if (candidates.isEmpty()) {
            return List.of();
        }

        List<SearchHit> hits = new ArrayList<>();
        for (StyleChunk chunk : candidates) {
            float[] embedding = chunk.getEmbedding();
            if (embedding == null || embedding.length == 0) {
                continue;
            }
            double score = cosineSimilarity(queryVector, embedding);
            if (score >= minScore) {
                hits.add(new SearchHit(chunk.getId(), chunk.getDocumentId(),
                        chunk.getSeqNo(), chunk.getContent(), score));
            }
        }
        return hits.stream()
                .sorted(Comparator.comparingDouble(SearchHit::score).reversed())
                .limit(topK)
                .toList();
    }

    /** 余弦相似度（维度不一致直接抛，不做截断对齐） */
    private double cosineSimilarity(float[] a, float[] b) {
        if (a.length != b.length) {
            throw new IllegalStateException(
                    "Embedding 模型已变更，请重建向量索引（维度 " + b.length + " ≠ 查询 " + a.length + "）");
        }
        double dot = 0;
        double normA = 0;
        double normB = 0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        double denominator = Math.sqrt(normA) * Math.sqrt(normB);
        return denominator == 0 ? 0 : dot / denominator;
    }

    @Override
    public void deleteByDocumentId(Long documentId) {
        chunkRepository.deleteByDocumentId(documentId);
    }

    @Override
    public long countByDocumentId(Long documentId) {
        return chunkRepository.countByDocumentId(documentId);
    }

    @Override
    public Optional<IndexMeta> getIndexMeta() {
        // 全库共享同一 Embedding 配置（写入时守护），取任一块的三元组即索引指纹
        return chunkRepository.findAll().stream()
                .filter(c -> c.getEmbedding() != null && c.getEmbedding().length > 0)
                .findFirst()
                .map(c -> new IndexMeta(c.getEmbeddingProvider(),
                        c.getEmbeddingModel(), c.getEmbeddingDim()));
    }
}