package com.inkforge.review.rule;

import com.inkforge.review.ReviewContext;
import org.springframework.stereotype.Component;

/**
 * TagRelevanceRule（任务 M1-11，B-4 LLM 规则）：标签相关性——
 * 标签与内容主题是否匹配、蹭无关热门标签识别。
 */
@Component
public class TagRelevanceRule extends AbstractLlmRule {

    @Override
    public String ruleId() {
        return "TagRelevanceRule";
    }

    @Override
    public int order() {
        return 750;
    }

    @Override
    protected String rulePrompt(ReviewContext ctx) {
        return """
                审查以下小红书技术笔记的标签与内容相关性：
                1. 每个标签是否与正文主题真实相关；
                2. 是否存在蹭无关热门标签的行为；
                3. 标签组合是否有利于目标读者（学 Java/编程的人）找到这篇内容。

                输出格式（严格遵守）：
                结论: PASS 或 WARN 或 FAIL
                问题: 逐条说明不相关/可疑标签（全部相关则写"标签与内容相关"）
                位置: 指出问题标签
                建议: 给出更贴切的标签组合建议

                待审内容：
                标题：%s
                标签：%s
                正文：%s
                """.formatted(ctx.getTitle(),
                String.join(" ", ctx.getTags()),
                ctx.getContent().length() > 300 ? ctx.getContent().substring(0, 300) : ctx.getContent());
    }
}