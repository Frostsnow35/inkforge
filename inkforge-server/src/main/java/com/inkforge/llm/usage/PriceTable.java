package com.inkforge.llm.usage;

import com.inkforge.config.InkForgeProperties;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 内置价格表（任务 M0-9，H-3 成本估算；单位：元/千 token，2026 量级，可经
 * application.yml 的 inkforge.price-table 覆盖——设计 11.6）。
 *
 * <p>模型按前缀匹配（如 glm-4-flash 与 glm-4-flashx 均命中 glm-4-flash 档）；
 * 未命中按 0 估算（宁低估不高估，预算告警只做提示不阻断）。
 */
@Slf4j
@Component
public class PriceTable {

    /** 默认价目：{输入, 输出} 元/千 token */
    private static final Map<String, double[]> DEFAULT_TABLE = Map.ofEntries(
            Map.entry("glm-4-flash", new double[]{0.0, 0.0}),
            Map.entry("glm-4-plus", new double[]{0.05, 0.05}),
            Map.entry("glm-4-air", new double[]{0.001, 0.001}),
            Map.entry("deepseek-chat", new double[]{0.002, 0.008}),
            Map.entry("deepseek-reasoner", new double[]{0.004, 0.016}),
            Map.entry("qwen-plus", new double[]{0.0008, 0.002}),
            Map.entry("qwen-turbo", new double[]{0.0003, 0.0006}),
            Map.entry("embedding", new double[]{0.0005, 0.0}));

    private final InkForgeProperties properties;

    public PriceTable(InkForgeProperties properties) {
        this.properties = properties;
    }

    /** 估算人民币成本（元）；模型未命中价目表按 0 估算 */
    public double estimate(String model, long promptTokens, long completionTokens) {
        double[] price = matchPrice(model);
        double cost = price[0] * promptTokens / 1000.0
                + price[1] * completionTokens / 1000.0;
        return Math.round(cost * 10000) / 10000.0;
    }

    private double[] matchPrice(String model) {
        if (model == null) {
            return new double[]{0, 0};
        }
        // yml 覆盖优先（精确匹配）
        Map<String, Map<String, Double>> overrides = properties.getPriceTable();
        if (overrides.containsKey(model)) {
            Map<String, Double> entry = overrides.get(model);
            return new double[]{entry.getOrDefault("in", 0.0), entry.getOrDefault("out", 0.0)};
        }
        // 内置表前缀匹配
        return DEFAULT_TABLE.entrySet().stream()
                .filter(e -> model.startsWith(e.getKey()))
                .findFirst()
                .map(Map.Entry::getValue)
                .orElseGet(() -> {
                    log.debug("模型 {} 未命中价格表，按 0 估算", model);
                    return new double[]{0, 0};
                });
    }
}