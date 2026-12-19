package com.inkforge.llm.provider;

import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.web.client.ResourceAccessException;

/**
 * OpenAI 兼容策略基类（设计 6.5）：三家 Provider 的差异仅在
 * 类型标识 / base-url / 兼容路径 / Embedding 支持，其余共享。
 *
 * <p>test() 采用最小化调用（maxTokens=1 的 "ping"）控制验证成本；
 * extractUsage 适配 Spring AI ChatResponse 的 usage 元数据（OpenAI 兼容三家结构一致）。
 */
public abstract class AbstractOpenAiCompatibleStrategy implements LlmProviderStrategy {

    /** OpenAI 兼容端点的 chat 路径（默认 /v1/chat/completions；智谱等覆写） */
    protected String completionsPath() {
        return "/v1/chat/completions";
    }

    /** OpenAI 兼容端点的 embeddings 路径（默认 /v1/embeddings；智谱等覆写） */
    protected String embeddingsPath() {
        return "/v1/embeddings";
    }

    @Override
    public ChatModel buildChatModel(LlmProviderSettings cfg, String model) {
        OpenAiApi api = OpenAiApi.builder()
                .baseUrl(cfg.baseUrl())
                .apiKey(cfg.apiKey())
                .completionsPath(completionsPath())
                .embeddingsPath(embeddingsPath())
                .build();
        return OpenAiChatModel.builder()
                .openAiApi(api)
                .defaultOptions(org.springframework.ai.openai.OpenAiChatOptions.builder()
                        .model(model)
                        .build())
                .build();
    }

    @Override
    public ConnectivityResult test(LlmProviderSettings cfg) {
        String model = cfg.firstChatModel();
        if (model == null) {
            return ConnectivityResult.other("未配置可用模型");
        }
        try {
            ChatModel chatModel = buildChatModel(cfg, model);
            chatModel.call(new Prompt("ping",
                    org.springframework.ai.openai.OpenAiChatOptions.builder()
                            .model(model)
                            .maxTokens(1)
                            .build()));
            return ConnectivityResult.ok("连通成功（模型：" + model + "）");
        } catch (NonTransientAiException e) {
            String msg = String.valueOf(e.getMessage());
            if (msg.contains("401") || msg.contains("403") || msg.contains("Unauthorized")) {
                return ConnectivityResult.auth(msg);
            }
            return ConnectivityResult.apiError(msg);
        } catch (ResourceAccessException e) {
            return ConnectivityResult.network(e.getMessage());
        } catch (Exception e) {
            return ConnectivityResult.other(e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    @Override
    public UsageInfo extractUsage(Object rawResponse) {
        if (rawResponse instanceof org.springframework.ai.chat.model.ChatResponse response) {
            ChatResponseMetadata metadata = response.getMetadata();
            if (metadata == null || metadata.getUsage() == null) {
                return UsageInfo.empty();
            }
            Usage usage = metadata.getUsage();
            // Number 转换兼容 Integer/Long 的版本差异
            return new UsageInfo(
                    numberOf(usage.getPromptTokens()),
                    numberOf(usage.getCompletionTokens()),
                    numberOf(usage.getTotalTokens()));
        }
        return UsageInfo.empty();
    }

    private static int numberOf(Number value) {
        return value == null ? 0 : value.intValue();
    }
}