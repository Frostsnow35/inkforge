package com.inkforge.stylelib.service;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.config.InkForgeProperties;
import com.inkforge.event.StyleDocProcessEvent;
import com.inkforge.llm.embedding.EmbeddingProvider;
import com.inkforge.llm.embedding.EmbeddingProviderFactory;
import com.inkforge.rag.InkVectorStore;
import com.inkforge.stylelib.entity.StyleDocument;
import com.inkforge.stylelib.repository.StyleChunkRepository;
import com.inkforge.stylelib.repository.StyleDocRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/**
 * 风格文档异步处理管道（任务 M3-3，C-3）：
 * 解析 → 分块（TextChunker）→ 批量向量化（EmbeddingProvider）→ upsert 入库
 * → 状态流转 PROCESSING → DONE（chunk_count 回填）/ FAILED（fail_reason）。
 * 失败支持 reprocess 重置重跑；进度经 StyleDocProcessEvent → SSE 推送（C-3）。
 */
@Slf4j
@Service
public class StyleDocProcessPipeline {

    private final StyleDocRepository docRepository;
    private final StyleChunkRepository chunkRepository;
    private final TextChunker textChunker;
    private final EmbeddingProviderFactory embeddingProviderFactory;
    private final InkVectorStore vectorStore;
    private final ApplicationEventPublisher eventPublisher;
    private final InkForgeProperties properties;

    public StyleDocProcessPipeline(StyleDocRepository docRepository,
                                   StyleChunkRepository chunkRepository,
                                   TextChunker textChunker,
                                   EmbeddingProviderFactory embeddingProviderFactory,
                                   InkVectorStore vectorStore,
                                   ApplicationEventPublisher eventPublisher,
                                   InkForgeProperties properties) {
        this.docRepository = docRepository;
        this.chunkRepository = chunkRepository;
        this.textChunker = textChunker;
        this.embeddingProviderFactory = embeddingProviderFactory;
        this.vectorStore = vectorStore;
        this.eventPublisher = eventPublisher;
        this.properties = properties;
    }

    /** 上传/reprocess 后触发异步处理（daemon 线程，不阻塞上传响应） */
    public void submitAsync(Long documentId) {
        CompletableFuture.runAsync(() -> process(documentId));
    }

    /** 同步执行完整管道（可被测试与 reprocess 直接调用） */
    public void process(Long documentId) {
        StyleDocument doc = docRepository.findById(documentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.MANUSCRIPT_NOT_FOUND,
                        "styleDoc id=" + documentId));
        doc.setStatus(StyleDocument.STATUS_PROCESSING);
        doc.setFailReason(null);
        docRepository.save(doc);
        publish(doc, 0);

        try {
            EmbeddingProvider embeddingProvider = embeddingProviderFactory.create();

            // 1. 分块（C-2：段落边界 + seq_no）
            var chunks = textChunker.chunk(doc.getRawText());
            if (chunks.isEmpty()) {
                throw new IllegalStateException("文档内容为空，无法分块");
            }

            // 2. 批量向量化
            List<String> texts = chunks.stream().map(c -> c.content()).toList();
            List<float[]> embeddings = embeddingProvider.embedBatch(texts);
            if (embeddings.size() != chunks.size()) {
                throw new IllegalStateException("向量化数量与分块数量不一致");
            }

            // 3. 重建向量（先清旧块再写——C-6/reprocess 语义）
            vectorStore.deleteByDocumentId(documentId);
            List<InkVectorStore.ChunkVector> vectors = new ArrayList<>();
            for (int i = 0; i < chunks.size(); i++) {
                vectors.add(new InkVectorStore.ChunkVector(documentId,
                        chunks.get(i).seqNo(), chunks.get(i).content(),
                        embeddings.get(i), embeddingProvider.providerType(),
                        embeddingProvider.modelName(), embeddingProvider.dimension()));
            }
            vectorStore.upsertChunks(vectors);

            // 4. DONE：chunk_count 回填
            doc.setStatus(StyleDocument.STATUS_DONE);
            doc.setChunkCount(chunks.size());
            docRepository.save(doc);
            publish(doc, chunks.size());
            log.info("风格文档处理完成：id={} name={} chunks={}",
                    documentId, doc.getName(), chunks.size());
        } catch (Exception e) {
            doc.setStatus(StyleDocument.STATUS_FAILED);
            doc.setFailReason(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            docRepository.save(doc);
            publish(doc, 0);
            log.error("风格文档处理失败：id={} reason={}", documentId, doc.getFailReason());
        }
    }

    private void publish(StyleDocument doc, Integer chunkCount) {
        eventPublisher.publishEvent(new StyleDocProcessEvent(this, doc.getId(),
                doc.getStatus(), chunkCount, doc.getFailReason()));
    }
}