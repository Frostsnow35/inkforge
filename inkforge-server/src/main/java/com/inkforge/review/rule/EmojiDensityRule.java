package com.inkforge.review.rule;

import com.inkforge.review.AbstractReviewRule;
import com.inkforge.review.ReviewContext;
import org.springframework.stereotype.Component;

/**
 * EmojiDensityRule（任务 M1-10，B-4 确定性规则）：
 * 统计正文 emoji 密度（个/百字），阈值取 inkforge.review.emoji-per-100-chars（拍板#3 可调）。
 * 无 emoji 或偏离区间 → WARN（不判 FAIL——emoji 属体裁优化项）。
 */
@Component
public class EmojiDensityRule extends AbstractReviewRule {

    @Override
    public String ruleId() {
        return "EmojiDensityRule";
    }

    @Override
    public int order() {
        return 100;
    }

    @Override
    public void evaluate(ReviewContext ctx) {
        String content = ctx.getContent();
        int total = content.length();
        long emojiCount = content.codePoints()
                .filter(cp -> (cp >= 0x1F300 && cp <= 0x1FAFF)
                        || (cp >= 0x2600 && cp <= 0x27BF)
                        || cp == 0x2728 || cp == 0x2705 || cp == 0x274C)
                .count();
        double per100 = emojiCount * 100.0 / Math.max(1, total);
        int min = ctx.getRules().getEmojiPer100Chars().getMin();
        int max = ctx.getRules().getEmojiPer100Chars().getMax();

        if (emojiCount == 0 && min == 0) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.PASS,
                    "按阈值 0~0 无需 emoji", "-", "-");
        } else if (emojiCount == 0) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.WARN,
                    "正文没有任何 emoji", "-",
                    "在开头钩子与结尾互动处添加 1~3 个表情");
        } else if (per100 < min) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.WARN,
                    String.format("emoji 密度 %.1f/百字 低于下限 %d", per100, min),
                    "-", "再补充 1~2 个表情增强小红书阅读氛围");
        } else if (per100 > max) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.WARN,
                    String.format("emoji 过密 %.1f/百字 超过上限 %d", per100, max),
                    "-", "删减部分表情，保持每百字 1~3 个");
        } else {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.PASS,
                    String.format("emoji 密度 %.1f/百字（%d 个）", per100, emojiCount),
                    "-", "-");
        }
    }
}