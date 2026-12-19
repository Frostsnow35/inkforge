package com.inkforge.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;


import com.inkforge.common.util.SensitiveDataConverter;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySource;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.core.env.MapPropertySource;

/**
 * 任务 M0-4 验收测试：配置绑定 + 必填校验中文提示 + 日志脱敏。
 */
class InkForgeConfigTest {

    /** 以 yml 风格的属性源做内存绑定（不启动 Spring 上下文） */
    private InkForgeProperties bindFullProps() {
        Map<String, Object> props = new HashMap<>();
        props.put("inkforge.llm.active-provider-seed", "DEEPSEEK");
        props.put("inkforge.security.key-file", "~/.inkforge/secret.key");
        props.put("inkforge.review.emoji-per-100-chars.min", 1);
        props.put("inkforge.review.emoji-per-100-chars.max", 3);
        props.put("inkforge.review.title-max-length", 20);
        props.put("inkforge.review.body-max-length", 1000);
        props.put("inkforge.review.tag-count.min", 3);
        props.put("inkforge.review.tag-count.max", 8);
        props.put("inkforge.review.tag-content-overlap-min", 1);
        props.put("inkforge.review.title-hook-score-min", 60);
        props.put("inkforge.review.parallel-llm-rules", 1);
        props.put("inkforge.budget.monthly-limit-yuan", 50);
        props.put("inkforge.budget.warn-percent-1", 80);
        props.put("inkforge.budget.warn-percent-2", 100);
        for (String task : new String[]{"WRITER", "EDITOR", "PLANNER", "RETRO", "REVISE", "EMBEDDING"}) {
            props.put("inkforge.model-seeds." + task + ".provider", "DEEPSEEK");
            props.put("inkforge.model-seeds." + task + ".model", "deepseek-chat");
        }
        props.put("inkforge.agent.max-concurrent", 2);
        props.put("inkforge.rag.chunk-size", 500);
        props.put("inkforge.rag.chunk-overlap", 80);

        MapPropertySource source = new MapPropertySource("test", props);
        Iterable<ConfigurationPropertySource> sources =
                ConfigurationPropertySources.from(Collections.singletonList(source));
        return new Binder(sources)
                .bind("inkforge", Bindable.of(InkForgeProperties.class)).get();
    }

    /** 验收（d）：inkforge.review.* 阈值可通过 InkForgeProperties 读取核对 */
    @Test
    void bindAndVerifyReviewThresholds() {
        InkForgeProperties props = bindFullProps();
        props.verify(); // 不抛异常即通过校验

        assertEquals(20, props.getReview().getTitleMaxLength());
        assertEquals(1000, props.getReview().getBodyMaxLength());
        assertEquals(1, props.getReview().getEmojiPer100Chars().getMin());
        assertEquals(3, props.getReview().getEmojiPer100Chars().getMax());
        assertEquals(3, props.getReview().getTagCount().getMin());
        assertEquals(8, props.getReview().getTagCount().getMax());
        assertEquals(60, props.getReview().getTitleHookScoreMin());
        assertEquals(1, props.getReview().getParallelLlmRules());
    }

    /** 验收（b）：缺 key-file 启动失败并输出明确中文提示 */
    @Test
    void missingKeyFileFailsWithChineseMessage() {
        InkForgeProperties props = bindFullProps();
        props.getSecurity().setKeyFile(null);

        IllegalStateException ex =
                assertThrows(IllegalStateException.class, props::verify);
        assertTrue(ex.getMessage().contains("配置校验失败"),
                "提示应为中文且包含「配置校验失败」，实际：" + ex.getMessage());
        assertTrue(ex.getMessage().contains("key-file"),
                "提示应指出缺失项 key-file，实际：" + ex.getMessage());
    }

    /** 验收（c）：含 sk- 特征的日志字符串被掩码 */
    @Test
    void sensitiveKeyIsMasked() {
        String raw = "provider api key = sk-abc123def456xyz，请勿泄露";

        String masked = new SensitiveDataConverter().mask(raw);

        assertFalse(masked.contains("sk-abc123def456xyz"), "完整 Key 不得出现在日志输出");
        assertTrue(masked.contains("sk-****"), "应输出 sk-**** 前缀掩码");
        assertTrue(masked.endsWith("请勿泄露"), "掩码不得破坏其余文本");
    }
}