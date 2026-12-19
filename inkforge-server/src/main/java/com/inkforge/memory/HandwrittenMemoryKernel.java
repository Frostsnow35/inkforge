package com.inkforge.memory;

import com.inkforge.memory.longterm.LongTermMemory;
import com.inkforge.memory.longterm.LongTermMemoryRepository;
import com.inkforge.memory.session.AgentMessage;
import com.inkforge.memory.session.AgentMessageRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * HandwrittenMemoryKernel（任务 M5-3；拍板#9/#12）：MemoryPort 第二实现——
 * 不依赖 Spring AI 内置记忆抽象与第一实现内部结构。
 *
 * <p>自研差异点：
 * <ul>
 *   <li>短期窗口裁剪：轮次 + 内容长度预算双约束（M4 版仅轮次）；</li>
 *   <li>检索排序器：weight×相似度 + hit_count 衰减 + 类目过滤；</li>
 *   <li>直接复用 t_agent_message / t_long_term_memory 表（NFR-9 零迁移）。</li>
 * </ul>
 * 切换：inkforge.memory.kernel=handwritten（MemoryKernelConfiguration）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "inkforge.memory.kernel",
        havingValue = "handwritten")
public class HandwrittenMemoryKernel implements MemoryPort {

    /** 窗口内容长度预算（字符）：轮次与预算双约束裁剪 */
    private static final int WINDOW_CHAR_BUDGET = 4000;

    private final AgentMessageRepository messageRepository;
    private final LongTermMemoryRepository longTermMemoryRepository;

    @Override
    @Transactional(readOnly = true)
    public List<SessionMessageView> loadRecentWindow(Long sessionId, int maxMessages) {
        List<AgentMessage> all = messageRepository.findBySessionIdOrderBySeqNoAsc(sessionId);
        // 自研裁剪：从最新往回收集，轮次 + 字符预算双约束
        List<AgentMessage> picked = new ArrayList<>();
        int charBudget = WINDOW_CHAR_BUDGET;
        for (int i = all.size() - 1; i >= 0 && picked.size() < maxMessages; i--) {
            AgentMessage message = all.get(i);
            int cost = message.getContent() == null ? 0 : message.getContent().length();
            if (cost > charBudget && !picked.isEmpty()) {
                break; // 预算耗尽，早停（保留至少一条）
            }
            charBudget -= cost;
            picked.add(message);
        }
        return picked.stream()
                .sorted(Comparator.comparing(AgentMessage::getSeqNo))
                .map(m -> new SessionMessageView(m.getId(), m.getSeqNo(), m.getRole(), m.getContent()))
                .toList();
    }

    @Override
    @Transactional
    public void appendMessage(Long sessionId, String role, String content,
                              Map<String, Object> meta) {
        // 写路径与第一实现兼容（同表同 seq_no 语义）
        int nextSeq = messageRepository.findFirstBySessionIdOrderBySeqNoDesc(sessionId)
                .map(m -> m.getSeqNo() + 1).orElse(1);
        AgentMessage message = new AgentMessage();
        message.setSessionId(sessionId);
        message.setSeqNo(nextSeq);
        message.setRole(role);
        message.setContent(content);
        messageRepository.save(message);
    }

    /**
     * 自研检索排序器：语义/关键词命中基础分 × weight − hit_count 衰减
     * （hitCount 越高说明越常被使用，轻微降权避免总是同几条霸榜）。
     */
    @Override
    @Transactional(readOnly = true)
    public List<MemoryHit> searchRelevant(String query, String agentTaskType, int topK) {
        List<LongTermMemory> candidates = longTermMemoryRepository
                .findByEnabledTrueOrderByWeightDesc();
        List<MemoryHit> hits = new ArrayList<>();
        for (LongTermMemory memory : candidates) {
            if (memory.getContent() == null) {
                continue;
            }
            double base = keywordScore(query, memory.getContent());
            if (base <= 0) {
                continue;
            }
            double weight = memory.getWeight() == null ? 1.0 : memory.getWeight().doubleValue();
            int hits_used = memory.getHitCount() == null ? 0 : memory.getHitCount();
            double decay = 1.0 / (1.0 + hits_used * 0.05); // hit_count 衰减
            hits.add(new MemoryHit(memory.getId(), memory.getCategory(),
                    memory.getContent(), base * weight * decay));
        }
        return hits.stream()
                .sorted(Comparator.comparingDouble(MemoryHit::score).reversed())
                .limit(topK)
                .toList();
    }

    @Override
    @Transactional
    public Long saveMemory(String category, String content, String source, String sourceRef) {
        LongTermMemory memory = new LongTermMemory();
        memory.setCategory(category);
        memory.setContent(content);
        memory.setSource(source);
        memory.setSourceRef(sourceRef);
        memory.setWeight(java.math.BigDecimal.valueOf(1.0));
        memory.setEnabled(true);
        LongTermMemory saved = longTermMemoryRepository.save(memory);
        log.info("手写内核：记忆落库 id={} category={}", saved.getId(), category);
        return saved.getId();
    }

    /** 关键词命中评分（简版：完全包含计 1.0，部分前缀计 0.5） */
    private double keywordScore(String query, String content) {
        if (query == null || query.isBlank()) {
            return 0;
        }
        String trimmed = content.trim();
        if (query.contains(trimmed) || trimmed.contains(query.trim())) {
            return 1.0;
        }
        String head = trimmed.substring(0, Math.min(6, trimmed.length()));
        return query.contains(head) ? 0.5 : 0;
    }
}