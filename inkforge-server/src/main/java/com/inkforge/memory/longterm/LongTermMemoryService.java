package com.inkforge.memory.longterm;

import com.inkforge.config.InkForgeProperties;
import com.inkforge.llm.embedding.EmbeddingProvider;
import com.inkforge.llm.embedding.EmbeddingProviderFactory;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 长期记忆服务（任务 M4-2，E-4/E-5/E-6/D-6）：
 * searchRelevant——embedding 非空时语义检索（weight×相似度排序），
 * embedding 空/生成失败退化关键词匹配（验收：失败条目仍可被关键词命中）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LongTermMemoryService {

    private final com.inkforge.memory.longterm.LongTermMemoryRepository memoryRepository;
    private final EmbeddingProviderFactory embeddingProviderFactory;
    private final InkForgeProperties properties;

    /**
     * 记忆检索（E-5）：语义 + 关键词混合。语义命中按 weight×相似度排序；
     * 关键词命中的无向量条目按 weight 排序并入。
     */
    public List<MemorySearchHit> searchRelevant(String query, int topK) {
        List<LongTermMemory> candidates = memoryRepository
                .findByEnabledTrueOrderByWeightDesc();
        if (candidates.isEmpty()) {
            return List.of();
        }

        float[] queryVector = tryEmbed(query);
        List<MemorySearchHit> hits = new ArrayList<>();
        for (LongTermMemory memory : candidates) {
            if (!meaningful(memory.getContent())) continue;
            double score = 0;
            boolean semantic = false;
            if (queryVector != null && memory.getEmbedding() != null
                    && memory.getEmbedding().length == queryVector.length) {
                score = cosine(queryVector, memory.getEmbedding());
                semantic = true;
            }
            boolean keywordHit = keywordOverlap(query, memory.getContent());
            if (semantic || keywordHit) {
                double weight = memory.getWeight() == null ? 1.0 : memory.getWeight().doubleValue();
                hits.add(new MemorySearchHit(memory.getId(), memory.getCategory(),
                        memory.getContent(), Math.max(score, keywordHit ? 0.5 : 0) * weight,
                        memory.getHitCount() == null ? 0 : memory.getHitCount()));
            }
        }
        return hits.stream()
                .sorted(Comparator.comparingDouble(MemorySearchHit::score).reversed())
                .limit(topK)
                .toList();
    }

    public static boolean meaningful(String content) {
        return content != null && !content.isBlank()
                && !content.strip().matches("(?:暂无想法|暂无|暂时没有想法|没有想法|没想法|无|跳过|不复盘)[。.!！…]*");
    }

    /** 记忆写入（E-4/D-6）：写库 + 异步生成 embedding（失败允许 NULL） */
    @Transactional
    public Long saveMemory(String category, String content, String source, String sourceRef) {
        if (!meaningful(content)) {
            throw new com.inkforge.common.api.BusinessException(com.inkforge.common.api.ErrorCode.PARAM_INVALID,
                    "没有想法时可以直接跳过，不用写入记忆");
        }
        LongTermMemory memory = new LongTermMemory();
        memory.setCategory(category);
        memory.setContent(content);
        memory.setSource(source);
        memory.setSourceRef(sourceRef);
        memory.setWeight(java.math.BigDecimal.valueOf(1.0));
        memory.setEnabled(true);
        LongTermMemory saved = memoryRepository.save(memory);

        CompletableFuture.runAsync(() -> {
            try {
                EmbeddingProvider provider = embeddingProviderFactory.create();
                float[] embedding = provider.embed(content);
                saved.setEmbedding(embedding);
                memoryRepository.save(saved);
            } catch (Exception e) {
                log.warn("记忆 embedding 生成失败（允许为空，退化关键词检索）：{}", e.getMessage());
            }
        });
        return saved.getId();
    }

    /** 命中统计（E-5 检索时更新 hit_count/last_used_at） */
    @Transactional
    public void recordHits(List<Long> ids) {
        memoryRepository.findAllById(ids).forEach(m -> {
            m.setHitCount((m.getHitCount() == null ? 0 : m.getHitCount()) + 1);
            m.setLastUsedAt(java.time.Instant.now());
            memoryRepository.save(m);
        });
    }

    private float[] tryEmbed(String text) {
        try {
            EmbeddingProvider provider = embeddingProviderFactory.create();
            return provider.embed(text == null ? "" : text);
        } catch (Exception e) {
            log.warn("查询向量化失败（退化关键词检索）：{}", e.getMessage());
            return null;
        }
    }

    private boolean keywordOverlap(String query, String content) {
        if (query == null || query.isBlank() || content == null) {
            return false;
        }
        return content.contains(query.trim()) || query.trim().contains(content.trim().isEmpty()
                ? "###" : content.trim().substring(0, Math.min(4, content.trim().length())));
    }

    private double cosine(float[] a, float[] b) {
        double dot = 0;
        double normA = 0;
        double normB = 0;
        for (int i = 0; i < Math.min(a.length, b.length); i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        double denominator = Math.sqrt(normA) * Math.sqrt(normB);
        return denominator == 0 ? 0 : dot / denominator;
    }

    /** 检索命中视图 */
    public record MemorySearchHit(Long id, String category, String content,
                                  double score, int hitCount) {
    }
}