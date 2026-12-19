package com.inkforge.review.rule;

import com.inkforge.agent.core.AgentRunContext;
import com.inkforge.review.ReviewContext;
import org.springframework.stereotype.Component;

/**
 * StyleMatchRule（任务 M3-4 激活，C-5）：风格一致性意见——
 * isActive = 本次调用注入了个人风格片段（AgentRunContext.styleContext 非空）；
 * 评估维度：句式/语气/口头禅与个人风格的匹配性。
 * 继承 AbstractLlmRule（LLM 评估，执行失败标 FAILED 不中断链）。
 */
@Component
public class StyleMatchRule extends AbstractLlmRule {

    @Override
    public String ruleId() {
        return "StyleMatchRule";
    }

    @Override
    public int order() {
        return 800;
    }

    @Override
    public boolean isActive(ReviewContext ctx) {
        String styleContext = AgentRunContext.styleContext();
        return styleContext != null && !styleContext.isBlank();
    }

    @Override
    protected String rulePrompt(ReviewContext ctx) {
        return """
                评估以下小红书技术笔记与作者个人风格的匹配性。
                从三个维度判断：句式节奏、语气口吻、口头禅与标志性用词。

                输出格式（严格遵守）：
                结论: PASS 或 WARN
                问题: 匹配性评价与偏离说明（高度匹配则写"与个人风格高度匹配"）
                位置: 指出最偏离的段落或句子
                建议: 给出贴近个人风格的调整方向

                【作者个人风格参考片段】
                %s

                待审内容：
                标题：%s
                正文：%s
                """.formatted(AgentRunContext.styleContext(),
                ctx.getTitle(), ctx.getContent());
    }
}