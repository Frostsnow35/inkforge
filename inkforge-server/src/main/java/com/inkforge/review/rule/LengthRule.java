package com.inkforge.review.rule;

import com.inkforge.review.AbstractReviewRule;
import com.inkforge.review.ReviewContext;
import org.springframework.stereotype.Component;

/**
 * LengthRule（任务 M1-10，B-4 确定性规则）：
 * 标题≤20 字（FAIL 超长）、正文≤1000 字（FAIL 超长）、正文过薄（WARN）。
 */
@Component
public class LengthRule extends AbstractReviewRule {

    @Override
    public String ruleId() {
        return "LengthRule";
    }

    @Override
    public int order() {
        return 300;
    }

    @Override
    public void evaluate(ReviewContext ctx) {
        int titleLen = ctx.getTitle().length();
        int bodyLen = ctx.getContent().length();

        if (titleLen > ctx.getRules().getTitleMaxLength()) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.FAIL,
                    "标题超长（" + titleLen + " 字 > " + ctx.getRules().getTitleMaxLength() + " 字）",
                    "标题", "压缩到 " + ctx.getRules().getTitleMaxLength() + " 字以内，保留核心关键词");
        } else if (bodyLen > ctx.getRules().getBodyMaxLength()) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.FAIL,
                    "正文超长（" + bodyLen + " 字 > " + ctx.getRules().getBodyMaxLength() + " 字）",
                    "正文", "删减次要段落，聚焦一个核心卖点");
        } else if (bodyLen < 100) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.WARN,
                    "正文偏薄（" + bodyLen + " 字）", "正文",
                    "小红书笔记建议 300~1000 字，补充示例或步骤");
        } else {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.PASS,
                    "标题 " + titleLen + " 字、正文 " + bodyLen + " 字", "-", "-");
        }
    }
}