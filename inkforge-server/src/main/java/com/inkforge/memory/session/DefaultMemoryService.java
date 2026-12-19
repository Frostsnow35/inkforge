package com.inkforge.memory.session;

import com.inkforge.memory.MemoryPort;
import com.inkforge.memory.MemoryPort.MemoryHit;
import com.inkforge.memory.MemoryPort.SessionMessageView;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * MemoryPort 第一实现（任务 M4-1，E-3 短期窗口；拍板#9：自建表）。
 * 命名显式带 Default 前缀以示可替换（M5-3 HandwrittenMemoryKernel 切换）。
 * searchRelevant/saveMemory 由 M4-2 长期记忆域转正（当前占位返回空）。
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "inkforge.memory.kernel",
        havingValue = "default", matchIfMissing = true)
public class DefaultMemoryService implements MemoryPort {

    private final AgentSessionRepository sessionRepository;
    private final AgentMessageRepository messageRepository;

    @Override
    @Transactional(readOnly = true)
    public List<SessionMessageView> loadRecentWindow(Long sessionId, int maxMessages) {
        return messageRepository.findBySessionIdOrderBySeqNoAsc(sessionId).stream()
                .sorted(Comparator.comparing(AgentMessage::getSeqNo).reversed())
                .limit(maxMessages)
                .sorted(Comparator.comparing(AgentMessage::getSeqNo))
                .map(m -> new SessionMessageView(m.getId(), m.getSeqNo(), m.getRole(), m.getContent()))
                .toList();
    }

    @Override
    @Transactional
    public void appendMessage(Long sessionId, String role, String content,
                              Map<String, Object> meta) {
        int nextSeq = messageRepository.findFirstBySessionIdOrderBySeqNoDesc(sessionId)
                .map(m -> m.getSeqNo() + 1).orElse(1);
        AgentMessage message = new AgentMessage();
        message.setSessionId(sessionId);
        message.setSeqNo(nextSeq);
        message.setRole(role);
        message.setContent(content);
        if (meta != null && !meta.isEmpty()) {
            try {
                message.setMeta(new com.fasterxml.jackson.databind.ObjectMapper()
                        .writeValueAsString(meta));
            } catch (Exception ignored) {
                // meta 序列化失败不影响消息主体
            }
        }
        messageRepository.save(message);

        sessionRepository.findById(sessionId).ifPresent(session -> {
            session.setLastActiveAt(java.time.Instant.now()); // 触发 @PreUpdate 刷新
            sessionRepository.save(session);
        });
    }

    @Override
    public List<MemoryHit> searchRelevant(String query, String agentTaskType, int topK) {
        // M4-2 转正：长期记忆检索（weight×相似度排序 + 类别过滤）
        return List.of();
    }

    @Override
    public Long saveMemory(String category, String content, String source, String sourceRef) {
        // M4-2 转正：长期记忆写入
        return null;
    }
}