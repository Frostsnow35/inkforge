package com.inkforge.llm.provider;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Provider 策略注册器（任务 M0-6 验收项："以类型字符串定位策略实例"）。
 *
 * <p>Spring 自动收集所有 {@link LlmProviderStrategy} 实现构建映射——
 * 新增 Provider（含 F-7 自定义扩展）只需新增实现类，本类与调用方零改动。
 * M0-7 的 ProviderManager 在其上叠加缓存与 active 指针。
 */
@Component
public class LlmProviderRegistry {

    private final Map<String, LlmProviderStrategy> strategies;

    public LlmProviderRegistry(List<LlmProviderStrategy> strategyList) {
        this.strategies = strategyList.stream()
                .collect(Collectors.toUnmodifiableMap(
                        LlmProviderStrategy::providerType, Function.identity()));
    }

    /** 按类型字符串定位策略实例；未知类型返回 empty */
    public Optional<LlmProviderStrategy> byType(String type) {
        return Optional.ofNullable(strategies.get(type));
    }

    /** 当前已注册的全部 Provider 类型 */
    public Set<String> supportedTypes() {
        return strategies.keySet();
    }
}