package com.inkforge.llm.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.inkforge.llm.provider.impl.DeepSeekProviderStrategy;
import com.inkforge.llm.provider.impl.DashScopeProviderStrategy;
import com.inkforge.llm.provider.impl.ZhipuProviderStrategy;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 任务 M0-6 验收测试（不含真实连通——待用户备 Key 后执行）：
 * 类型定位 + Mock 策略零改动扩展（F-7 预留路径） + DeepSeek Embedding 不支持语义。
 */
class LlmProviderRegistryTest {

    private final List<LlmProviderStrategy> threeProviders = List.of(
            new DeepSeekProviderStrategy(),
            new ZhipuProviderStrategy(),
            new DashScopeProviderStrategy());

    /** 验收：以类型字符串定位三家策略实例 */
    @Test
    void locateStrategyByTypeString() {
        LlmProviderRegistry registry = new LlmProviderRegistry(threeProviders);

        assertEquals(DeepSeekProviderStrategy.class,
                registry.byType("DEEPSEEK").map(Object::getClass).orElse(null));
        assertEquals(ZhipuProviderStrategy.class,
                registry.byType("ZHIPU").map(Object::getClass).orElse(null));
        assertEquals(DashScopeProviderStrategy.class,
                registry.byType("DASHSCOPE").map(Object::getClass).orElse(null));
        assertTrue(registry.byType("UNKNOWN").isEmpty(), "未知类型返回 empty");
        assertEquals(3, registry.supportedTypes().size());
    }

    /** 验收（F-7 扩展性）：新增 Mock 策略并注册后，Registry/调用方零改动即可定位选用 */
    @Test
    void mockStrategyRegisteredWithZeroChange() {
        LlmProviderStrategy mock = new MockProviderStrategy();
        LlmProviderRegistry registry = new LlmProviderRegistry(concat(threeProviders, mock));

        assertTrue(registry.byType("MOCK").isPresent(), "Mock 策略应被注册定位");
        assertEquals(4, registry.supportedTypes().size(), "三家 + Mock = 4");
    }

    private static List<LlmProviderStrategy> concat(List<LlmProviderStrategy> base,
                                                    LlmProviderStrategy extra) {
        return java.util.stream.Stream.concat(base.stream(), java.util.stream.Stream.of(extra))
                .toList();
    }

    /** 验收：DeepSeek 无 Embedding 端点 → 返回 null（不支持语义，调用方判空） */
    @Test
    void deepSeekEmbeddingUnsupported() {
        DeepSeekProviderStrategy strategy = new DeepSeekProviderStrategy();
        LlmProviderSettings settings = new LlmProviderSettings(
                "DEEPSEEK", "https://api.deepseek.com", "sk-no-key-needed",
                List.of("deepseek-chat"), null);

        assertNull(strategy.buildEmbeddingProvider(settings),
                "DeepSeek 无 Embedding API，应返回 null 由调用方降级");
        assertEquals(UsageInfo.empty(), strategy.extractUsage(new Object()),
                "非 ChatResponse 输入应返回空用量");
    }

    /** F-7 演示用 Mock 策略（测试类内部定义即"新增实现类零改动注册"） */
    static class MockProviderStrategy extends AbstractOpenAiCompatibleStrategy {
        @Override
        public String providerType() {
            return "MOCK";
        }

        @Override
        public com.inkforge.llm.embedding.EmbeddingProvider buildEmbeddingProvider(
                LlmProviderSettings cfg) {
            return null;
        }
    }
}