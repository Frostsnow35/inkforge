package com.inkforge.stylelib.repository;

import com.inkforge.stylelib.entity.StyleChunk;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;

/**
 * 风格分块仓储（t_style_chunk，任务 M3-2）。
 * 相似度计算在应用层（MySqlVectorStore），仓储只提供数据访问。
 */
public interface StyleChunkRepository extends JpaRepository<StyleChunk, Long> {

    List<StyleChunk> findByDocumentIdOrderBySeqNoAsc(Long documentId);

    long countByDocumentId(Long documentId);

    Optional<StyleChunk> findFirstByEmbeddingDim(Integer embeddingDim);

    @Modifying
    void deleteByDocumentId(Long documentId);
}