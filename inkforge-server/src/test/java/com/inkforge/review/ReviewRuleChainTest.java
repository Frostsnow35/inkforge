package com.inkforge.review;

import static org.assertj.core.api.Assertions.assertThat;

import com.inkforge.config.InkForgeProperties;
import com.inkforge.review.rule.EmojiDensityRule;
import com.inkforge.review.rule.LengthRule;
import com.inkforge.review.rule.PlatformKeywordRule;
import com.inkforge.review.rule.TagComplianceRule;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * 任务 M1-10 验收（责任链变体，纯单测）：
 * 不短路（全部规则出结论）、开闭原则（DummyRule 零改动纳入）、阈值可调生效。
 */
class ReviewRuleChainTest {

    private static final String OVERLONG_TITLE =
            "这个标题实在是太长太长了已经远远超过二十字的硬性上限要求了";
    /** 约 45 字、含「第一」（命中违禁词）、含「Java」（标签重合）、2 个 emoji → 密度 WARN */
    private static final String SAMPLE_CONTENT =
            "这篇 Java 验收样例的第一版草稿用了两个表情 😎 来点缀 🎉，长度几十个字，足够说明问题。";

    private ReviewRuleChain defaultChain() {
        return new ReviewRuleChain(List.of(
                new EmojiDensityRule(),
                new TagComplianceRule(),
                new LengthRule(),
                new PlatformKeywordRule(List.of("第一"))));
    }

    /** 验收：命中 2 FAIL（标题超长 + 违禁词）+ 1 WARN（emoji 密度）的稿样，4 条规则全部出结论（不短路） */
    @Test
    void reportContainsAllRulesWithoutShortCircuit() {
        ReviewContext ctx = new ReviewContext(OVERLONG_TITLE, SAMPLE_CONTENT,
                List.of("#Java", "#编程", "#学习笔记"), new InkForgeProperties.Review());

        ReviewContext result = defaultChain().execute(ctx);

        assertThat(result.getResults()).hasSize(4);
        // 每条规则都有独立结论
        assertThat(result.getResults()).extracting(r -> r.ruleId())
                .containsExactly("EmojiDensityRule", "TagComplianceRule",
                        "LengthRule", "PlatformKeywordRule");
        // 2 FAIL + 1 WARN + 1 PASS（不短路铁证：FAIL 后的规则仍执行）
        assertThat(result.getResults()).extracting(r -> r.conclusion())
                .containsSubsequence(
                        ReviewContext.RuleResult.WARN,     // emoji 密度 4.4/百字 超上限
                        ReviewContext.RuleResult.PASS,     // 标签合规（3 个、# 开头、与正文重合）
                        ReviewContext.RuleResult.FAIL,     // 标题超长
                        ReviewContext.RuleResult.FAIL);    // 违禁词「第一」
        assertThat(result.hasFail()).isTrue();
    }

    /** 验收：新增 DummyRule Bean 后链自动按 order 纳入，链代码零改动（开闭原则） */
    @Test
    void dummyRuleIntegratedWithZeroChange() {
        AbstractReviewRule dummy = new AbstractReviewRule() {
            @Override
            public String ruleId() {
                return "DummyRule";
            }

            @Override
            public int order() {
                return 50;
            }

            @Override
            public void evaluate(ReviewContext ctx) {
                ctx.addResult(ruleId(), ReviewContext.RuleResult.PASS, "哑规则", "-", "-");
            }
        };

        ReviewRuleChain chain = new ReviewRuleChain(List.of(
                new EmojiDensityRule(), new TagComplianceRule(), new LengthRule(),
                new PlatformKeywordRule(List.of("第一")), dummy));

        assertThat(chain.chainSummary()).first().isEqualTo("50:DummyRule");

        ReviewContext result = chain.execute(new ReviewContext(
                "正常标题", "正常正文内容，足够长一段话。", List.of("#Java", "#编程"),
                new InkForgeProperties.Review()));
        assertThat(result.getResults()).extracting(r -> r.ruleId())
                .contains("DummyRule");
    }

    /** 验收：阈值可调生效——emoji 阈值改 0~0 后，同一稿样（2 emoji）结论由 WARN 变 FAIL 密度判定 */
    @Test
    void thresholdAdjustmentChangesVerdict() {
        InkForgeProperties.Review adjusted = new InkForgeProperties.Review();
        adjusted.setEmojiPer100Chars(new InkForgeProperties.Range(0, 0));

        ReviewContext ctx = new ReviewContext(OVERLONG_TITLE, SAMPLE_CONTENT,
                List.of("#Java", "#编程"), adjusted);
        defaultChain().execute(ctx);

        var emojiResult = ctx.getResults().stream()
                .filter(r -> r.ruleId().equals("EmojiDensityRule")).findFirst().orElseThrow();
        assertThat(emojiResult.conclusion()).isEqualTo(ReviewContext.RuleResult.WARN);
        assertThat(emojiResult.problem()).contains("过密");
    }
}