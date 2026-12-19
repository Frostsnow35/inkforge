package com.inkforge.review.rule;

import com.inkforge.review.AbstractReviewRule;
import com.inkforge.review.ReviewContext;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * TagComplianceRule（任务 M1-10，B-4 确定性规则）：
 * 标签数量 3~8（FAIL 越界）、# 前缀（FAIL）、重复（WARN）、
 * 与正文关键词重合 ≥1（不重合 WARN——疑似蹭无关热门标签）。
 */
@Component
public class TagComplianceRule extends AbstractReviewRule {

    @Override
    public String ruleId() {
        return "TagComplianceRule";
    }

    @Override
    public int order() {
        return 200;
    }

    @Override
    public void evaluate(ReviewContext ctx) {
        var tags = ctx.getTags();
        int min = ctx.getRules().getTagCount().getMin();
        int max = ctx.getRules().getTagCount().getMax();

        if (tags.isEmpty()) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.FAIL,
                    "缺少标签", "-", "补充 3~8 个以 # 开头的领域标签");
            return;
        }

        List<String> violations = new java.util.ArrayList<>();
        Set<String> unique = new LinkedHashSet<>();
        for (String tag : tags) {
            if (!tag.startsWith("#")) {
                violations.add("「" + tag + "」未以 # 开头");
            }
            unique.add(tag);
        }
        if (!violations.isEmpty()) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.FAIL,
                    String.join("；", violations), "标签行", "全部标签以 # 开头");
            return;
        }
        if (tags.size() < min || tags.size() > max) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.FAIL,
                    "标签数量 " + tags.size() + " 越界（" + min + "~" + max + "）",
                    "标签行", "调整至 " + min + "~" + max + " 个");
            return;
        }
        if (unique.size() < tags.size()) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.WARN,
                    "存在重复标签", "标签行", "去重后保留 " + unique.size() + " 个");
            return;
        }

        // 与正文关键词重合 ≥1
        boolean overlapped = tags.stream()
                .anyMatch(t -> ctx.getContent().contains(t.substring(1)));
        if (!overlapped) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.WARN,
                    "标签与正文无关键词重合", "标签行",
                    "更换与内容强相关的标签，避免蹭无关热门标签");
        } else {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.PASS,
                    "标签 " + tags.size() + " 个，与正文关键词相关", "标签行", "-");
        }
    }
}