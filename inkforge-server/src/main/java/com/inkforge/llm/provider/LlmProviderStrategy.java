package com.inkforge.llm.provider;

import com.inkforge.llm.embedding.EmbeddingProvider;
import org.springframework.ai.chat.model.ChatModel;

/**
 * LLM Provider 策略接口（设计 6.5，任务 M0-6；策略模式核心学习点）。
 *
 * <p>三家提供商（DeepSeek / 智谱 GLM / 通义 DashScope）基于 OpenAI 兼容端点接入，
 * 彼此为对等算法族，可互换；新增 Provider = 新增实现类 + 注册，调用方零改动（F-7）。
 * 运行时切换的上下文角色由 {@link LlmProviderRegistry}（定位）与 ProviderManager
 * （M0-7 缓存与 active 指针）承担。
 */
public interface LlmProviderStrategy {

    /** 提供商类型标识（DEEPSEEK / ZHIPU / DASHSCOPE，与 t_llm_provider_config.provider_type 对应） */
    String providerType();

    /**
     * 构建 Spring AI ChatModel（每次运行装配，保证配置变更即时生效——设计 6.1）。
     *
     * @param cfg   提供商配置（地址/Key/模型清单）
     * @param model 本次任务使用的模型名（来自 t_model_config 分级映射）
     */
    ChatModel buildChatModel(LlmProviderSettings cfg, String model);

    /**
     * 构建 EmbeddingProvider。
     *
     * @return 无 Embedding 端点的提供商（如 DeepSeek）返回 null——调用方须判空并给出
     *         "当前提供商不支持 Embedding" 提示（C-7 降级语义）
     */
    EmbeddingProvider buildEmbeddingProvider(LlmProviderSettings cfg);

    /** F-2 连通性测试：成功/失败 + 原因（网络错/鉴权错/接口错区分） */
    ConnectivityResult test(LlmProviderSettings cfg);

    /** H-1 用量提取：各家 usage 字段适配为统一结构 */
    UsageInfo extractUsage(Object rawResponse);
}