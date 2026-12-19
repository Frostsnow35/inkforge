package com.inkforge.memory;

import java.util.List;
import java.util.Map;

/**
 * 记忆端口（任务 M4-1，设计 5.8 四方法；拍板#9：自建表不绑框架内置记忆）。
 *
 * <p>签名即 M5 手写内核替换的契约：DefaultMemoryService 为第一实现，
 * M5-3 HandwrittenMemoryKernel 经 @ConditionalOnProperty 切换（对外行为不变，NFR-9）。
 */
public interface MemoryPort {

    /** 短期窗口：按会话取最近 N 条消息（E-3，正序返回） */
    List<SessionMessageView> loadRecentWindow(Long sessionId, int maxMessages);

    /** 会话消息追加（seq_no 递增，E-1/E-3） */
    void appendMessage(Long sessionId, String role, String content,
                       Map<String, Object> meta);

    /** 长期记忆检索（E-5）：M4-2 转正（weight×相似度 + 类别过滤） */
    List<MemoryHit> searchRelevant(String query, String agentTaskType, int topK);

    /** 长期记忆写入（E-4/E-6/D-6：复盘沉淀/决策监听/手动添加三条触发源） */
    Long saveMemory(String category, String content, String source, String sourceRef);

    /** 会话消息视图 */
    record SessionMessageView(Long id, Integer seqNo, String role, String content) {
    }

    /** 记忆命中视图 */
    record MemoryHit(Long id, String category, String content, double score) {
    }
}