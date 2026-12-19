package com.inkforge.llm.client.advisor;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

/**
 * 2. StyleRagAdvisor（C-4/C-5/C-7，任务 M3-4）：
 * 链序位 2 保留。风格片段注入的实际时机在 ChatClientFactory 装配层
 * （systemPrompt 追加 AgentRunContext.styleContext，由 StyleContextService 准备）——
 * 本 Advisor 负责链位占位与 C-7 空态语义（NOTICE:NO_STYLE 由流式端点从
 * AgentRunContext.drainNotices() 读取下发）。M5 手写内核时升级为 request 改写形态。
 */
@Component
public class StyleRagAdvisor extends AbstractInkForgeAdvisor {

    public static final int ORDER = 200;

    public StyleRagAdvisor() {
        super("StyleRagAdvisor", ORDER);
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