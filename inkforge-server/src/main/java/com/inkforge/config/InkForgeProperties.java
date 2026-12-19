package com.inkforge.config;

import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * inkforge.* 应用配置绑定（设计 9.2，任务 M0-4）。
 *
 * <p>分层原则：本类承载 yml 种子/默认值；Provider 配置、模型分级、预算等
 * 运行时配置以数据库为准（UI 修改即时生效），由后续任务按需读取覆盖。
 *
 * <p>启动时执行 {@link #verify()}：必填项缺失或阈值非法时抛出
 * IllegalStateException（中文提示），阻止应用启动。
 */
@Slf4j
@Component
@ConfigurationProperties(prefix = "inkforge")
@Data
public class InkForgeProperties {

    /** 必须存在的模型分级任务类型（F-4，六种） */
    private static final Set<String> REQUIRED_TASK_TYPES =
            Set.of("WRITER", "EDITOR", "PLANNER", "RETRO", "REVISE", "EMBEDDING");

    private Llm llm = new Llm();
    private Map<String, ModelSeed> modelSeeds = Map.of();
    private Review review = new Review();
    private Budget budget = new Budget();
    private Timeout timeout = new Timeout();
    private Retry retry = new Retry();
    private Agent agent = new Agent();
    private Memory memory = new Memory();
    private Rag rag = new Rag();
    private Cache cache = new Cache();
    private Autosave autosave = new Autosave();
    private Security security = new Security();
    /** 价格表覆盖（元/千 token：model → {in, out}；空 = 用 PriceTable 内置默认表，设计 11.6） */
    private Map<String, Map<String, Double>> priceTable = Map.of();

    /** 启动校验 + 核对日志（验收：缺 key-file 启动失败给中文提示；阈值可读取并打印核对） */
    @PostConstruct
    public void verify() {
        java.util.List<String> problems = new java.util.ArrayList<>();

        if (security.keyFile == null || security.keyFile.isBlank()) {
            problems.add("inkforge.security.key-file 未配置（AES 主密钥路径，NFR-7）");
        }
        if (review.titleMaxLength <= 0) {
            problems.add("inkforge.review.title-max-length 必须大于 0");
        }
        if (review.bodyMaxLength <= 0) {
            problems.add("inkforge.review.body-max-length 必须大于 0");
        }
        checkRange(problems, "inkforge.review.emoji-per-100-chars", review.emojiPer100Chars);
        checkRange(problems, "inkforge.review.tag-count", review.tagCount);
        if (review.titleHookScoreMin < 0 || review.titleHookScoreMin > 100) {
            problems.add("inkforge.review.title-hook-score-min 必须在 0~100 之间");
        }
        if (budget.monthlyLimitYuan <= 0) {
            problems.add("inkforge.budget.monthly-limit-yuan 必须大于 0");
        }
        if (!modelSeeds.keySet().containsAll(REQUIRED_TASK_TYPES)) {
            problems.add("inkforge.model-seeds 缺少任务类型："
                    + Set.copyOf(REQUIRED_TASK_TYPES.stream()
                            .filter(t -> !modelSeeds.containsKey(t)).toList()));
        }
        if (agent.maxConcurrent <= 0) {
            problems.add("inkforge.agent.max-concurrent 必须大于 0");
        }
        if (rag.chunkSize <= rag.chunkOverlap) {
            problems.add("inkforge.rag.chunk-size 必须大于 chunk-overlap");
        }

        if (!problems.isEmpty()) {
            throw new IllegalStateException("墨坊配置校验失败：" + String.join("；", problems)
                    + "（请检查 application.yml 后重启）");
        }

        log.info("墨坊配置核对：审稿阈值 emoji[{}~{}/百字] 标题≤{}字 正文≤{}字 标签[{}~{}个] 钩子≥{}分 | "
                        + "预算{}元/月 警戒{}%/{}% | LLM超时{}s 审稿上限{}s | Agent任务槽{} | "
                        + "RAG块{}重叠{} Top{} | 记忆窗口{}轮 | 模型分级{}",
                review.emojiPer100Chars.min, review.emojiPer100Chars.max,
                review.titleMaxLength, review.bodyMaxLength,
                review.tagCount.min, review.tagCount.max, review.titleHookScoreMin,
                budget.monthlyLimitYuan, budget.warnPercent1, budget.warnPercent2,
                timeout.llmCallSeconds, timeout.reviewChainSeconds,
                agent.maxConcurrent, rag.chunkSize, rag.chunkOverlap, rag.topK,
                memory.shortTermWindowRounds, modelSeeds);
    }

    private void checkRange(List<String> problems, String name, Range range) {
        if (range == null || range.min > range.max || range.min < 0) {
            problems.add(name + " 非法（要求 0 ≤ min ≤ max）");
        }
    }

    @Data
    public static class Llm {
        private String activeProviderSeed = "DEEPSEEK";
        private List<ProviderMeta> providers = List.of();
    }

    @Data
    public static class ProviderMeta {
        private String type;
        private String baseUrl;
        private List<String> models = List.of();
    }

    @Data
    public static class ModelSeed {
        private String provider;
        private String model;
    }

    @Data

    public static class Range {
        private int min;
        private int max;

        public Range() {
        }

        public Range(int min, int max) {
            this.min = min;
            this.max = max;
        }
    }

    @Data
    public static class Review {
        /** 代码级默认（与 yml 种子一致），保证纯 new 场景（测试/防御）也有合法区间 */
        private Range emojiPer100Chars = new Range(1, 3);
        private int titleMaxLength = 20;
        private int bodyMaxLength = 1000;
        private Range tagCount = new Range(3, 8);
        private int tagContentOverlapMin = 1;
        private int titleHookScoreMin = 60;
        private String platformKeywordFile = "classpath:review/banned-words.txt";
        private int parallelLlmRules = 1;
    }

    @Data
    public static class Budget {
        private double monthlyLimitYuan = 50;
        private int warnPercent1 = 80;
        private int warnPercent2 = 100;
    }

    @Data
    public static class Timeout {
        private int llmCallSeconds = 60;
        private int reviewChainSeconds = 60;
    }

    @Data
    public static class Retry {
        private int maxAttempts = 3;
        private long backoffInitialMs = 1000;
        private double backoffMultiplier = 2.0;
    }

    @Data
    public static class Agent {
        private int maxConcurrent = 2;
        private boolean queueVisible = true;
    }

    @Data
    public static class Memory {
        private int shortTermWindowRounds = 10;
        private int longTermTopK = 5;
    }

    @Data
    public static class Rag {
        private int chunkSize = 500;
        private int chunkOverlap = 80;
        private int topK = 5;
        private double minScore = 0.35;
    }

    @Data
    public static class Cache {
        private boolean enabled = true;
        private int ttlDays = 30;
    }

    @Data
    public static class Autosave {
        private long intervalMs = 2000;
    }

    @Data
    public static class Security {
        private String keyFile = "~/.inkforge/secret.key";
    }
}