package com.inkforge.stylelib.service;

import com.inkforge.agent.core.AgentRunContext;
import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.config.InkForgeProperties;
import com.inkforge.llm.embedding.EmbeddingProvider;
import com.inkforge.llm.embedding.EmbeddingProviderFactory;
import com.inkforge.manuscript.entity.Manuscript;
import com.inkforge.manuscript.repository.ManuscriptRepository;
import com.inkforge.rag.InkVectorStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 风格上下文服务（任务 M3-4，C-4/C-5/C-7）：
 * 向量检索命中片段 → 写入 AgentRunContext.styleContext（Advisor 装配与
 * StyleMatchRule 评估读取）；未命中/关闭 → 置空 + NOTICE:NO_STYLE 收集（C-7 空态）。
 * 受稿件级 style_enabled 开关控制（C-4 WHERE 语义）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StyleContextService {

    private final EmbeddingProviderFactory embeddingProviderFactory;
    private final InkVectorStore vectorStore;
    private final ManuscriptRepository manuscriptRepository;
    private final InkForgeProperties properties;

    /**
     * 按稿件准备风格上下文：稿件 style_enabled 开关（C-4）→ 以稿件正文为查询
     * 向量检索 Top-K 片段 → 命中写 styleContext，未命中/库空收集 NOTICE:NO_STYLE（C-7）。
     * 检索失败不阻断（置空降级）。
     */
    public void prepareForManuscript(Long manuscriptId) {
        Manuscript manuscript = manuscriptRepository.findById(manuscriptId).orElse(null);
        boolean enabled = manuscript == null || manuscript.isStyleEnabled();
        prepare(enabled, manuscript == null ? "" : manuscript.getContent());
    }

    /** 无稿件场景（默认启用） */
    public void prepareDefault(String queryText) {
        prepare(true, queryText);
    }

    private void prepare(boolean enabled, String queryText) {
        AgentRunContext.setStyleEnabled(enabled);
        if (!enabled) {
            AgentRunContext.setStyleContext(null); // C-4 关闭：不注入、不提示
            return;
        }
        try {
            EmbeddingProvider provider = embeddingProviderFactory.create();
            String query = queryText == null ? "" : queryText;
            float[] queryVector = provider.embed(
                    query.length() > 300 ? query.substring(0, 300) : query);
            var hits = vectorStore.similaritySearch(queryVector,
                    properties.getRag().getTopK(), properties.getRag().getMinScore());
            if (hits.isEmpty()) {
                AgentRunContext.setStyleContext(null);
                AgentRunContext.addNotice("NO_STYLE"); // C-7 空态
                log.debug("风格检索未命中（库空或低于 minScore）");
                return;
            }
            StringBuilder context = new StringBuilder(
                    "【个人风格参考片段——模仿句式/语气/用词习惯，不要照抄内容】\n");
            for (var hit : hits) {
                String snippet = hit.content().length() > 150
                        ? hit.content().substring(0, 150) : hit.content();
                context.append("- ").append(snippet).append('\n');
            }
            AgentRunContext.setStyleContext(context.toString());
            log.info("风格注入：命中 {} 片段", hits.size());
        } catch (BusinessException e) {
            AgentRunContext.setStyleContext(null);
            AgentRunContext.addNotice("NO_STYLE");
            log.warn("风格检索失败（降级为无风格）：{}", e.getMessage());
        } catch (Exception e) {
            AgentRunContext.setStyleContext(null);
            AgentRunContext.addNotice("NO_STYLE");
            log.warn("风格检索异常（降级为无风格）：{}", e.getMessage());
        }
    }
}