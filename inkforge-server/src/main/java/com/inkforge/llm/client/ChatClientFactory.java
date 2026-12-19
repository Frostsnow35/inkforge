package com.inkforge.llm.client;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.llm.client.advisor.LongTermMemoryAdvisor;
import com.inkforge.llm.client.advisor.MemoryWindowAdvisor;
import com.inkforge.llm.client.advisor.ResultCacheAdvisor;
import com.inkforge.llm.client.advisor.StyleRagAdvisor;
import com.inkforge.llm.client.advisor.UsageRecordingAdvisor;
import com.inkforge.llm.provider.ProviderManager;
import com.inkforge.llm.provider.entity.ModelConfig;
import com.inkforge.llm.provider.repository.ModelConfigRepository;
import com.inkforge.llm.usage.UsageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.api.Advisor;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * ChatClientFactory（任务 M0-8；工厂模式学习点——设计 6.1）：
 * 按任务类型屏蔽"分级配置 → ChatModel → Advisor 链"的构造细节，
 * 调用方只认 build(taskType)。
 *
 * <p>关键机制：**每次运行时装配**（构建成本低，保证 Provider/模型/参数修改即时生效——
 * 配合 ProviderManager 缓存，只有 ChatModel 实例按需重建）。
 * Advisor 链顺序固化（设计 6.1 表）：
 * 1 ResultCache → 2 StyleRag → 3 LongTermMemory → 4 MemoryWindow → 5 UsageRecording。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatClientFactory {

    private final ProviderManager providerManager;
    private final ModelConfigRepository modelConfigRepository;
    private final ResultCacheAdvisor resultCacheAdvisor;
    private final StyleRagAdvisor styleRagAdvisor;
    private final LongTermMemoryAdvisor longTermMemoryAdvisor;
    private final MemoryWindowAdvisor memoryWindowAdvisor;
    private final UsageService usageService;

    /**
     * 按任务类型构建 ChatClient（每次运行装配；M0-8 兼容入口）。
     *
     * @param taskType WRITER / EDITOR / PLANNER / RETRO / REVISE / EMBEDDING
     */
    public ChatClient build(String taskType) {
        return build(taskType, null);
    }

    /** 指定 system 提示（AgentFactory Definition 非空时使用），null 回落占位骨架 */
    public ChatClient build(String taskType, String systemPromptOverride) {
        ModelConfig config = modelConfigRepository.findByTaskType(taskType)
                .orElseThrow(() -> new BusinessException(ErrorCode.CONFIG_MISSING,
                        "任务档位不存在：" + taskType));
        if (config.getProviderId() == null || config.getProviderId() == 0) {
            throw new BusinessException(ErrorCode.CONFIG_MISSING,
                    "任务档位 " + taskType + " 尚未配置 Provider（请在设置页完成模型分级）");
        }
        return buildFor(taskType, config.getProviderId(), config.getModelName(),
                systemPromptOverride, config.getTemperature(), config.getMaxTokens(),
                java.util.List.of());
    }

    /**
     * 直接按 providerId + model 装配（降级/预览路径，任务 M1-6/M2-2）：
     * UsageRecordingAdvisor 的上下文取传入值，保证降级调用用量归属正确；
     * systemPromptOverride 为 null 时回落占位骨架；tools 非空时经 defaultTools 挂载。
     */
    public ChatClient buildFor(String taskType, Long providerId, String model,
                               String systemPromptOverride,
                               java.math.BigDecimal temperature, Integer maxTokens,
                               List<Object> tools) {
        if (providerId == null || providerId == 0) {
            throw new BusinessException(ErrorCode.CONFIG_MISSING,
                    "任务档位 " + taskType + " 尚未配置 Provider（请在设置页完成模型分级）");
        }
        ChatModel chatModel = providerManager.getChatModel(providerId, model);
        String providerName = providerManager.requireProvider(providerId).getName();

        UsageRecordingAdvisor usageAdvisor = new UsageRecordingAdvisor(usageService,
                taskType, providerId, providerName, model);

        // 顺序固化（设计 6.1）：执行顺序由 getOrder 决定，此处仅按装配序打印核对
        List<Advisor> chain = List.of(resultCacheAdvisor, styleRagAdvisor,
                longTermMemoryAdvisor, memoryWindowAdvisor, usageAdvisor);
        log.info("ChatClient 装配：taskType={} provider={} model={} advisor顺序={} tools={}",
                taskType, providerName, model,
                chain.stream().map(a -> a.getOrder() + ":" + a.getName()).toList(),
                tools == null ? 0 : tools.size());

        var clientBuilder = ChatClient.builder(chatModel)
                .defaultSystem(systemPromptOverride != null
                        ? systemPromptOverride : systemPromptSkeletonFor(taskType))
                .defaultOptions(OpenAiChatOptions.builder()
                        .model(model)
                        .temperature(temperature == null ? 0.7 : temperature.doubleValue())
                        .maxTokens(maxTokens)
                        .build())
                .defaultAdvisors(chain);
        if (tools != null && !tools.isEmpty()) {
            clientBuilder = clientBuilder.defaultTools(tools.toArray());
        }
        return clientBuilder.build();
    }

    /** system 提示骨架占位（真实现：M1-6 AgentDefinition.systemPromptSkeleton） */
    private String systemPromptSkeletonFor(String taskType) {
        return switch (taskType) {
            case "WRITER" -> "你是小红书技术内容写手（占位骨架：M1-6 由 AgentDefinition 提供完整提示词）。";
            case "EDITOR" -> "你是小红书技术内容编辑部审稿人（占位骨架：M1-6 由 AgentDefinition 提供完整提示词）。";
            case "PLANNER" -> "你是选题策划（占位骨架：M1-6 由 AgentDefinition 提供完整提示词）。";
            default -> "你是墨坊 InkForge 的内容助手（占位骨架：M1-6 由 AgentDefinition 提供完整提示词）。";
        };
    }
}