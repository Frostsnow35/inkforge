package com.inkforge.review.rule;

import com.inkforge.review.ReviewContext;
import org.springframework.stereotype.Component;

/**
 * TitleHookRule（任务 M1-11，B-4 LLM 规则）：标题钩子四维打分——
 * 数字承诺/悬念反问/痛点直击/反差对比（各 25 分，满分 100），
 * 低于 60 分报 WARN 不判 FAIL（标题是主观优化项）。
 */
@Component
public class TitleHookRule extends AbstractLlmRule {

    @Override
    public String ruleId() {
        return "TitleHookRule";
    }

    @Override
    public int order() {
        return 700;
    }

    @Override
    protected String rulePrompt(ReviewContext ctx) {
        return """
                给以下小红书技术笔记的标题打分（钩子强度，满分 100）。
                四个维度各 25 分：数字承诺（含数字/量化）、悬念反问（疑问/留白）、
                痛点直击（踩坑/避雷/焦虑缓解）、反差对比（前后/新旧/意料之外）。

                输出格式（严格遵守）：
                结论: PASS 或 WARN（低于 60 分必须 WARN）
                问题: 各维度得分与缺失说明（如"数字 25 / 悬念 0 / 痛点 25 / 反差 10 = 60 分"）
                位置: 标题
                建议: 给出 1 个改进后的标题候选

                待审标题：%s
                （正文供参考：%s）
                """.formatted(ctx.getTitle(),
                ctx.getContent().length() > 200 ? ctx.getContent().substring(0, 200) : ctx.getContent());
    }
}