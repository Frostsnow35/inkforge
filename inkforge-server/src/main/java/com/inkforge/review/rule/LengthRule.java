package com.inkforge.review.rule;

import com.inkforge.review.AbstractReviewRule;
import com.inkforge.review.ReviewContext;
import org.springframework.stereotype.Component;

/**
 * LengthRule（任务 M1-10，B-4 确定性规则）：
 * 标题≤20 字（FAIL 超长）、正文≤1000 字（FAIL 超长）、
 * 正文不足 200 字视为空壳（FAIL），200~300 字偏薄（WARN）。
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
        int titleLen = visualLength(ctx.getTitle());
        int bodyLen = visualLength(ctx.getContent());

        if (titleLen > ctx.getRules().getTitleMaxLength()) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.FAIL,
                    "标题超长（" + titleLen + " 字 > " + ctx.getRules().getTitleMaxLength() + " 字）",
                    "标题", "压缩到 " + ctx.getRules().getTitleMaxLength() + " 字以内，保留核心关键词");
        } else if (bodyLen > ctx.getRules().getBodyMaxLength()) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.FAIL,
                    "正文超长（" + bodyLen + " 字 > " + ctx.getRules().getBodyMaxLength() + " 字）",
                    "正文", "删减次要段落，聚焦一个核心卖点");
        } else if (bodyLen < 200) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.FAIL,
                    "正文过短（" + bodyLen + " 字），缺少实质内容", "正文",
                    "补足 300~800 字：给出步骤、示例或代码，不要只写标题与口号");
        } else if (bodyLen < 300) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.WARN,
                    "正文偏薄（" + bodyLen + " 字）", "正文",
                    "建议补到 300 字以上，加入具体步骤或示例");
        } else {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.PASS,
                    "标题 " + titleLen + " 字、正文 " + bodyLen + " 字", "-", "-");
        }
    }

    /** 视觉长度：忽略空白、emoji 与变体选择符，避免「Spring Boot3…🚀」被误判超长 */
    private int visualLength(String text) {
        if (text == null || text.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            i += Character.charCount(codePoint);
            if (Character.isWhitespace(codePoint)) {
                continue;
            }
            if (codePoint >= 0x1F000 && codePoint <= 0x1FAFF) {
                continue;
            }
            if (codePoint >= 0x2600 && codePoint <= 0x27BF) {
                continue;
            }
            if (codePoint == 0xFE0F || codePoint == 0x200D) {
                continue;
            }
            count++;
        }
        return count;
    }
}