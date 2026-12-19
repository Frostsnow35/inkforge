package com.inkforge.stylelib.service;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.config.InkForgeProperties;
import com.inkforge.llm.embedding.EmbeddingProvider;
import com.inkforge.rag.InkVectorStore;
import com.inkforge.stylelib.entity.StyleChunk;
import com.inkforge.stylelib.entity.StyleDocument;
import com.inkforge.stylelib.repository.StyleChunkRepository;
import com.inkforge.stylelib.repository.StyleDocRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * 风格文档服务（任务 M3-1，C-1/C-3/C-6）：上传、列表、分块预览、
 * 重处理、级联删除、状态查询。
 */
@Service
@RequiredArgsConstructor
public class StyleDocService {

    private final StyleDocRepository docRepository;
    private final StyleChunkRepository chunkRepository;
    private final InkVectorStore vectorStore;
    private final StyleDocProcessPipeline processPipeline;
    private final com.inkforge.llm.embedding.EmbeddingProviderFactory embeddingProviderFactory;
    private final InkForgeProperties properties;

    /** 上传（C-1）：multipart 文件 + docType 三选一必选；触发异步处理管道 */
    @Transactional
    public StyleDocument upload(MultipartFile file, String docType) {
        List.of(StyleDocument.TYPE_REPRESENTATIVE, StyleDocument.TYPE_NOTE,
                        StyleDocument.TYPE_DEVLOG)
                .stream().filter(t -> t.equals(docType)).findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.PARAM_INVALID,
                        "docType 必须为 REPRESENTATIVE / NOTE / DEVLOG"));
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "上传文件为空");
        }
        String name = file.getOriginalFilename() == null ? "未命名" : file.getOriginalFilename();
        String rawText;
        try {
            rawText = new String(file.getBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "文件读取失败（请使用 UTF-8 文本文件）");
        }
        if (rawText.isBlank()) {
            throw new BusinessException(ErrorCode.PARAM_INVALID, "文件内容为空");
        }

        StyleDocument doc = new StyleDocument();
        doc.setName(name);
        doc.setDocType(docType);
        doc.setRawText(rawText);
        doc.setCharCount(rawText.length());
        doc.setStatus(StyleDocument.STATUS_PROCESSING);
        StyleDocument saved = docRepository.save(doc);
        processPipeline.submitAsync(saved.getId()); // 异步管道（M3-3）
        return saved;
    }

    /** 列表：类型与关键词筛选（C-6） */
    @Transactional(readOnly = true)
    public Page<StyleDocument> list(String docType, String keyword, int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        boolean hasType = docType != null && !docType.isBlank();
        boolean hasKeyword = keyword != null && !keyword.isBlank();
        if (hasType && hasKeyword) {
            return docRepository.findByDocTypeAndNameContainingIgnoreCase(
                    pageable, docType, keyword);
        }
        if (hasType) {
            return docRepository.findByDocType(pageable, docType);
        }
        if (hasKeyword) {
            return docRepository.findByNameContainingIgnoreCase(pageable, keyword);
        }
        return docRepository.findAllByOrderByCreatedAtDesc(pageable);
    }

    /** 分块预览（C-2 引用定位：文档名 + 块序号 + 内容） */
    @Transactional(readOnly = true)
    public List<StyleChunk> chunks(Long id) {
        requireDoc(id);
        return chunkRepository.findByDocumentIdOrderBySeqNoAsc(id);
    }

    /** 失败重处理（C-3）：状态重置后重跑管道 */
    @Transactional
    public void reprocess(Long id) {
        StyleDocument doc = requireDoc(id);
        doc.setStatus(StyleDocument.STATUS_PROCESSING);
        docRepository.save(doc);
        processPipeline.submitAsync(id);
    }

    /** 级联删除（C-6）：文档 + 关联向量数据同步清理 */
    @Transactional
    public void delete(Long id) {
        requireDoc(id);
        vectorStore.deleteByDocumentId(id);
        chunkRepository.deleteByDocumentId(id);
        docRepository.deleteById(id);
    }

    /** 状态查询（轮询兜底，正常走 SSE） */
    @Transactional(readOnly = true)
    public StyleDocument status(Long id) {
        return requireDoc(id);
    }

    /** 检索测试（任务 M3-5 调试入口）：文本 → 向量化 → TopK 片段与分数 + 索引指纹（11.4） */
    public java.util.Map<String, Object> searchTest(String text) {
        try {
            EmbeddingProvider provider = embeddingProviderFactory.create();
            float[] query = provider.embed(text == null ? "" : text);
            var hits = vectorStore.similaritySearch(query,
                    properties.getRag().getTopK(), properties.getRag().getMinScore());
            var meta = vectorStore.getIndexMeta().orElse(null);
            return java.util.Map.of(
                    "indexMeta", meta == null ? java.util.Map.of()
                            : java.util.Map.of("provider", meta.provider(),
                            "model", meta.model(), "dim", meta.dim()),
                    "hits", hits.stream().map(h -> java.util.Map.of(
                            "chunkId", h.chunkId(),
                            "documentId", h.documentId(),
                            "seqNo", h.seqNo(),
                            "score", Math.round(h.score() * 10000) / 10000.0,
                            "content", h.content())).toList());
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            // 维度漂移等检索失败：返回明确错误信息（11.4"重建向量索引"提示由前端透出）
            return java.util.Map.of(
                    "indexMeta", java.util.Map.of(),
                    "hits", List.of(),
                    "error", e.getMessage() == null ? "检索失败" : e.getMessage());
        }
    }

    /** 维度漂移一键重建：全部文档重跑处理管道（11.4，任务 M3-6 漂移演练） */
    public void rebuildAll() {
        docRepository.findAll().forEach(doc -> processPipeline.submitAsync(doc.getId()));
    }

    private StyleDocument requireDoc(Long id) {
        return docRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.MANUSCRIPT_NOT_FOUND,
                        "styleDoc id=" + id));
    }
}