package com.inkforge.llm.provider;

import com.inkforge.common.api.BusinessException;
import com.inkforge.common.api.ErrorCode;
import com.inkforge.config.SecurityKeyManager;
import com.inkforge.infra.config.AppConfigService;
import com.inkforge.llm.provider.entity.LlmProviderConfig;
import com.inkforge.llm.provider.repository.LlmProviderConfigRepository;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.stereotype.Component;

/**
 * ProviderManager（F-3，任务 M0-7；策略模式的上下文角色）：
 * <ul>
 *   <li>ChatModel 实例缓存（key = providerId:model，懒加载）——避免每次调用重建；</li>
 *   <li>配置变更失效缓存（Key/地址修改后下次调用重建）；</li>
 *   <li>active 指针持久化于 t_app_config（provider.active_id），重启不丢（NFR-3）。</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProviderManager {

    private final LlmProviderRegistry registry;
    private final SecurityKeyManager securityKeyManager;
    private final LlmProviderConfigRepository providerRepository;
    private final AppConfigService appConfigService;

    private final Map<String, ChatModel> chatModelCache = new ConcurrentHashMap<>();

    /** 获取指定 Provider + 模型的 ChatModel（懒加载缓存） */
    public ChatModel getChatModel(Long providerId, String model) {
        String cacheKey = providerId + ":" + model;
        return chatModelCache.computeIfAbsent(cacheKey, key -> {
            LlmProviderConfig cfg = requireProvider(providerId);
            LlmProviderStrategy strategy = strategyOf(cfg);
            ChatModel chatModel = strategy.buildChatModel(toSettings(cfg), model);
            log.info("构建 ChatModel：provider={} model={}", cfg.getName(), model);
            return chatModel;
        });
    }

    /** 配置变更失效该 Provider 的全部缓存（Key/地址修改后调用） */
    public void invalidate(Long providerId) {
        String prefix = providerId + ":";
        chatModelCache.keySet().removeIf(key -> key.startsWith(prefix));
    }

    /** 当前 active Provider 指针（t_app_config 持久化）；未设置返回 empty */
    public Long getActiveProviderId() {
        return appConfigService.getLong(AppConfigService.KEY_ACTIVE_PROVIDER).orElse(null);
    }

    /** 切换 active Provider（F-3，不重启即时生效——ChatClient 每次运行装配） */
    public void setActiveProviderId(Long providerId) {
        requireProvider(providerId);
        appConfigService.set(AppConfigService.KEY_ACTIVE_PROVIDER, String.valueOf(providerId));
        log.info("active Provider 已切换：id={}", providerId);
    }

    /** 配置实体 → 策略入参（解密 Key 仅在内存流转） */
    public LlmProviderSettings toSettings(LlmProviderConfig cfg) {
        return new LlmProviderSettings(
                cfg.getProviderType(),
                cfg.getBaseUrl(),
                securityKeyManager.decryptToString(cfg.getApiKeyCipher()),
                cfg.getModels(),
                null); // embeddingModel 由 M3 的 ModelConfig EMBEDDING 档填充
    }

    public LlmProviderConfig requireProvider(Long providerId) {
        return providerRepository.findById(providerId)
                .orElseThrow(() -> new BusinessException(ErrorCode.PROVIDER_NOT_FOUND,
                        "id=" + providerId));
    }

    public LlmProviderStrategy strategyOf(LlmProviderConfig cfg) {
        return registry.byType(cfg.getProviderType())
                .orElseThrow(() -> new BusinessException(ErrorCode.PROVIDER_TYPE_UNKNOWN,
                        cfg.getProviderType()));
    }
}