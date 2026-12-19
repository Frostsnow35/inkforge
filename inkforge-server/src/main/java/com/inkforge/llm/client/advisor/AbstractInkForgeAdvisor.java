package com.inkforge.llm.client.advisor;

import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisor;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import reactor.core.publisher.Flux;

/**
 * Advisor 骨架基类（任务 M0-8）：直通实现（pass-through），
 * 固化名称与顺序位；各 Advisor 的真实现随后续里程碑填充。
 *
 * <p>同时实现 Call/Stream 两个接口，保证 call() 与 stream() 调用走同一链。
 */
public abstract class AbstractInkForgeAdvisor implements CallAdvisor, StreamAdvisor {

    private final String name;
    private final int order;

    protected AbstractInkForgeAdvisor(String name, int order) {
        this.name = name;
        this.order = order;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public int getOrder() {
        return order;
    }

    /** 占位：直通（真实现见各 Advisor 类的 TODO 与对应里程碑任务） */
    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        return chain.nextCall(request);
    }

    /** 占位：直通（真实现见各 Advisor 类的 TODO 与对应里程碑任务） */
    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request,
                                                 StreamAdvisorChain chain) {
        return chain.nextStream(request);
    }
}