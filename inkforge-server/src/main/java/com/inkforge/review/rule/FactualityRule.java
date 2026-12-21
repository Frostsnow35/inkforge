package com.inkforge.review.rule;

import com.inkforge.review.ReviewContext;
import org.springframework.stereotype.Component;

/**
 * FactualityRule（任务 M1-11，B-4 LLM 规则）：技术事实性——
 * 表述错误/幻觉识别；temperature 0.2（事实判定低温）；
 * 模型不确定处输出"提醒人工确认"并以 WARN 呈现。
 */
@Component
public class FactualityRule extends AbstractLlmRule {

    @Override
    public String ruleId() {
        return "FactualityRule";
    }

    @Override
    public int order() {
        return 500;
    }

    @Override
    protected double temperature() {
        return 0.2;
    }

    @Override
    protected String rulePrompt(ReviewContext ctx) {
        return """
                只关注文中可核实的事实陈述，不质疑作者的感受、比喻和个人偏好。没有此类陈述时写 PASS。留意具体信息是否有误
                （版本号错误、API 名称错误、概念混淆、不存在的特性等）。

                输出格式（严格遵守）：
                结论: PASS 或 WARN 或 FAIL
                问题: 逐条列出错误表述（无则写"未发现明显技术错误"）
                位置: 指出错误所在段落或引用原文片段
                建议: 逐条给出修正后的表述

                注意：无法确证的内容标注"提醒人工确认"并以 WARN 呈现，不要凭空判 FAIL。

                待审内容：
                标题：%s
                正文：%s
                """.formatted(ctx.getTitle(), ctx.getContent());
    }
}