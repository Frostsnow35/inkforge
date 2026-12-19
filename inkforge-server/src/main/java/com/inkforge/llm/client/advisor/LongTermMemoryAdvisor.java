package com.inkforge.llm.client.advisor;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

/**
 * 3. LongTermMemoryAdvisor（E-5，任务 M4-2 转正）：
 * 链序位 3 保留。长期记忆注入的实际时机在 ChatClientFactory 装配层
 * （systemPrompt 追加 LongTermMemoryService.searchRelevant 命中的偏好/结论段，
 * 按 Agent 类型过滤注入类别——设计 5.8 读路径表）。
 * M5 手写内核时升级为 request 改写形态。
 */
@Component
public class LongTermMemoryAdvisor extends AbstractInkForgeAdvisor {

    public static final int ORDER = 300;

    public LongTermMemoryAdvisor() {
        super("LongTermMemoryAdvisor", ORDER);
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