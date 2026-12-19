package com.inkforge.llm.client.advisor;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

/**
 * 4. MemoryWindowAdvisor（E-3，任务 M4-1 真实现；拍板#9 自研窗口）：
 * 链序位 4 保留。会话窗口注入的实际时机在 ChatClientFactory 装配层
 * （systemPrompt 追加 AgentRunContext.currentSessionId 的最近窗口，
 * 由 MemoryPort.loadRecentWindow 提供——替代内置 ChatMemory）。
 * M5 手写内核时升级为 request 改写形态。
 */
@Component
public class MemoryWindowAdvisor extends AbstractInkForgeAdvisor {

    public static final int ORDER = 400;

    public MemoryWindowAdvisor() {
        super("MemoryWindowAdvisor", ORDER);
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        return chain.nextCall(request);
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request,
                                                 StreamAdvisorChain chain) {
        return chain.nextStream(request);
    }
}