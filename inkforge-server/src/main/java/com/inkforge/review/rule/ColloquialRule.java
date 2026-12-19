package com.inkforge.review.rule;

import com.inkforge.review.ReviewContext;
import org.springframework.stereotype.Component;

/**
 * ColloquialRule（任务 M1-11，B-4 LLM 规则）：口语化检查——
 * 翻译腔/论文腔识别，逐条例证（"被广泛应用于"→"到处都在用"式改写）。
 */
@Component
public class ColloquialRule extends AbstractLlmRule {

    @Override
    public String ruleId() {
        return "ColloquialRule";
    }

    @Override
    public int order() {
        return 600;
    }

    @Override
    protected String rulePrompt(ReviewContext ctx) {
        return """
                审查以下小红书技术笔记的口语化程度。识别翻译腔/论文腔表述
                （如"被广泛应用于""综上所述""具有…的特点""本文将介绍"等书面语病），
                逐条给出位置与口语化改写。

                输出格式（严格遵守）：
                结论: PASS 或 WARN 或 FAIL
                问题: 逐条列出书面语表述（无则写"口语化程度良好"）
                位置: 逐条指出所在句子
                建议: 逐条给出口语化改写

                注意：整篇书面语严重（≥3 处）判 FAIL，1~2 处判 WARN，无则 PASS。

                待审内容：
                标题：%s
                正文：%s
                """.formatted(ctx.getTitle(), ctx.getContent());
    }
}