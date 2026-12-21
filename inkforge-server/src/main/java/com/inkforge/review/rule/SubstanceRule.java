package com.inkforge.review.rule;

import com.inkforge.review.AbstractReviewRule;
import com.inkforge.review.ReviewContext;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * SubstanceRule（确定性规则）：正文实质内容检查。
 * 拦截「标题 + 分类罗列 + 标签」式的空壳文章：
 * 段落过少、以顿号堆砌名词、缺少具体做法/示例/原因，一律 FAIL。
 */
@Component
public class SubstanceRule extends AbstractReviewRule {

    private static final String[] CONCRETE_MARKERS = {
            "```", "`", "mvn", "npm", "curl", "@", "第一步", "第二步", "第三步",
            "1.", "2.", "3.", "因为", "所以", "如果", "报错", "异常", "解决", "原因"
    };

    @Override
    public String ruleId() {
        return "SubstanceRule";
    }

    @Override
    public int order() {
        return 310;
    }

    @Override
    public void evaluate(ReviewContext ctx) {
        String content = ctx.getContent() == null ? "" : ctx.getContent();
        List<String> paragraphs = Arrays.stream(content.split("\\n+"))
                .map(String::trim)
                .filter(paragraph -> !paragraph.isEmpty())
                .toList();

        if (paragraphs.size() < 4) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.FAIL,
                    "正文只有 " + paragraphs.size() + " 段，缺少展开", "正文",
                    "至少写 4 个自然段，每段给出一个具体做法、原因或例子");
            return;
        }

        long listLike = paragraphs.stream().filter(this::looksLikeList).count();
        if (listLike >= 2 || listLike * 100 / paragraphs.size() >= 40) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.FAIL,
                    "正文是分类罗列，不是完整文章", "正文",
                    "把「【分类】+顿号列举」改写成完整句子：每段说明怎么做、为什么、有什么坑");
            return;
        }

        if (Arrays.stream(CONCRETE_MARKERS).noneMatch(content::contains)) {
            ctx.addResult(ruleId(), ReviewContext.RuleResult.FAIL,
                    "正文缺少具体做法、示例或原因", "正文",
                    "补入步骤、代码/命令、报错信息或因果解释，不要只写口号");
            return;
        }

        ctx.addResult(ruleId(), ReviewContext.RuleResult.PASS,
                "正文 " + paragraphs.size() + " 段，含具体内容", "-", "-");
    }

    /** 一行里有 4 个以上顿号且没有句末标点，判定为罗列式 */
    private boolean looksLikeList(String paragraph) {
        long enumerations = paragraph.chars().filter(ch -> ch == '、').count();
        boolean hasSentenceMark = paragraph.contains("。")
                || paragraph.contains("？")
                || paragraph.contains("！")
                || paragraph.contains(".");
        return enumerations >= 4 && !hasSentenceMark;
    }
}