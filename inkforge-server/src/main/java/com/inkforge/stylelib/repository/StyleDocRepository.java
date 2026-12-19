package com.inkforge.stylelib.repository;

import com.inkforge.stylelib.entity.StyleDocument;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * 风格文档仓储（t_style_document，任务 M3-1）。
 */
public interface StyleDocRepository extends JpaRepository<StyleDocument, Long> {

    Page<StyleDocument> findByDocType(Pageable pageable, String docType);

    Page<StyleDocument> findByNameContainingIgnoreCase(Pageable pageable, String keyword);

    Page<StyleDocument> findByDocTypeAndNameContainingIgnoreCase(
            Pageable pageable, String docType, String keyword);

    Page<StyleDocument> findAllByOrderByCreatedAtDesc(Pageable pageable);

    List<StyleDocument> findByDocTypeIn(List<String> docTypes);
}