package com.inkforge.llm.embedding;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.llm.provider.LlmProviderRegistry;
import com.inkforge.llm.provider.LlmProviderSettings;
import com.inkforge.llm.provider.ProviderManager;
import com.inkforge.llm.provider.entity.LlmProviderConfig;
import com.inkforge.llm.provider.entity.ModelConfig;
import com.inkforge.llm.provider.repository.ModelConfigRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * EmbeddingProviderFactory（任务 M3-2；工厂 + 策略学习点）：
 * 按 t_model_config 的 EMBEDDING 档位构建策略实例（运行时可切——配置修改即时生效）。
 */
@Component
@RequiredArgsConstructor
public class EmbeddingProviderFactory {

    private final ModelConfigRepository modelConfigRepository;
    private final ProviderManager providerManager;
    private final LlmProviderRegistry registry;

    /** 按 EMBEDDING 档位构建 EmbeddingProvider（DeepSeek 等无 Embedding 端点的返回 null） */
    public EmbeddingProvider create() {
        ModelConfig config = modelConfigRepository.findByTaskType("EMBEDDING")
                .orElseThrow(() -> new BusinessException(ErrorCode.CONFIG_MISSING,
                        "EMBEDDING 档位不存在"));
        if (config.getProviderId() == null || config.getProviderId() == 0) {
            throw new BusinessException(ErrorCode.CONFIG_MISSING,
                    "EMBEDDING 档位尚未配置 Provider（请在设置页完成模型分级）");
        }
        LlmProviderConfig cfg = providerManager.requireProvider(config.getProviderId());
        var strategy = registry.byType(cfg.getProviderType())
                .orElseThrow(() -> new BusinessException(ErrorCode.PROVIDER_TYPE_UNKNOWN,
                        cfg.getProviderType()));

        LlmProviderSettings settings = new LlmProviderSettings(
                cfg.getProviderType(), cfg.getBaseUrl(),
                providerManagerDecrypt(cfg), cfg.getModels(), config.getModelName());
        return strategy.buildEmbeddingProvider(settings);
    }

    private String providerManagerDecrypt(LlmProviderConfig cfg) {
        // Key 解密复用 ProviderManager 的内存流转通道（避免暴露 SecurityKeyManager 细节）
        return providerManager.toSettings(cfg).apiKey();
    }
}