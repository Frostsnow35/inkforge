package com.inkforge.llm.client.advisor;

import com.inkforge.llm.usage.UsageService;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import reactor.core.publisher.Flux;

/**
 * 5. UsageRecordingAdvisor（H-1，任务 M0-9 真实现）：
 * 从响应 usage 元数据提取 token 数与耗时，写 t_token_usage
 * （task_type/provider/model/duration_ms/call_status/cost_estimated）。
 *
 * <p>携带每调用上下文（taskType/providerId/providerName/model）——
 * 由 ChatClientFactory.build(taskType) 每次构造（非单例 Bean），执行顺序位 500 不变。
 * call() 与 stream() 双路记录；调用异常留痕 call_status=FAILED（验收要求）。
 * 流式响应的 usage 在最后一帧（尽力提取，缺失记 0——call 路径必然可取）。
 */
@Slf4j
public class UsageRecordingAdvisor extends AbstractInkForgeAdvisor {

    public static final int ORDER = 500;

    private final UsageService usageService;
    private final String taskType;
    private final Long providerId;
    private final String providerName;
    private final String model;

    public UsageRecordingAdvisor(UsageService usageService, String taskType,
                                 Long providerId, String providerName, String model) {
        super("UsageRecordingAdvisor", ORDER);
        this.usageService = usageService;
        this.taskType = taskType;
        this.providerId = providerId;
        this.providerName = providerName;
        this.model = model;
    }

    @Override
    public ChatClientResponse adviseCall(ChatClientRequest request, CallAdvisorChain chain) {
        Instant start = Instant.now();
        ChatClientResponse response;
        try {
            response = chain.nextCall(request);
        } catch (Exception e) {
            record(start, 0, 0, "FAILED");
            throw e;
        }
        int[] tokens = extractTokens(response);
        record(start, tokens[0], tokens[1], "SUCCESS");
        return response;
    }

    @Override
    public Flux<ChatClientResponse> adviseStream(ChatClientRequest request,
                                                 StreamAdvisorChain chain) {
        Instant start = Instant.now();
        AtomicLong promptTokens = new AtomicLong();
        AtomicLong completionTokens = new AtomicLong();
        AtomicReference<Throwable> error = new AtomicReference<>();

        return chain.nextStream(request)
                .doOnNext(response -> {
                    int[] tokens = extractTokens(response);
                    promptTokens.addAndGet(tokens[0]);
                    completionTokens.addAndGet(tokens[1]);
                })
                .doOnError(error::set)
                .doFinally(signal -> {
                    if (error.get() != null) {
                        record(start, promptTokens.get(), completionTokens.get(), "FAILED");
                    } else {
                        record(start, promptTokens.get(), completionTokens.get(), "SUCCESS");
                    }
                });
    }

    /** 从 ChatClientResponse 提取 usage（Number 防御转换，兼容 Integer/Long） */
    private int[] extractTokens(ChatClientResponse response) {
        if (response == null || response.chatResponse() == null) {
            return new int[]{0, 0};
        }
        ChatResponseMetadata metadata = response.chatResponse().getMetadata();
        if (metadata == null || metadata.getUsage() == null) {
            return new int[]{0, 0};
        }
        Usage usage = metadata.getUsage();
        return new int[]{
                usage.getPromptTokens() == null ? 0 : usage.getPromptTokens(),
                usage.getCompletionTokens() == null ? 0 : usage.getCompletionTokens()
        };
    }

    private void record(Instant start, long promptTokens, long completionTokens,
                        String callStatus) {
        try {
            usageService.record(taskType, providerId, providerName, model,
                    promptTokens, completionTokens,
                    Duration.between(start, Instant.now()).toMillis(), callStatus);
        } catch (Exception e) {
            log.warn("用量记录失败（不影响调用结果）：{}", e.getMessage());
        }
    }
}