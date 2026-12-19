package com.inkforge.review;

/**
 * 审稿规则节点接口（任务 M1-10，B-4/B-5；责任链变体学习点）。
 *
 * <p>与经典"短路"责任链不同：本链为**不短路变体**——每条规则无条件执行，
 * 结果累积进 {@link ReviewContext}，链尾聚合为结构化报告
 * （结论 PASS/WARN/FAIL + 问题 + 原文位置 + 建议，B-5 单条不通过不中断）。
 * setNext 保留经典链形态（由 ReviewRuleChain 按 order 自动串链）。
 */
public interface ReviewRule {

    /** 规则标识（报告条目 ID，如 EmojiDensityRule） */
    String ruleId();

    /** 链序位（升序执行） */
    int order();

    /** 是否激活（StyleMatchRule 等条件规则由此控制；默认恒激活） */
    default boolean isActive(ReviewContext ctx) {
        return true;
    }

    /** 执行评估，结论写入 ctx.addResult(...) */
    void evaluate(ReviewContext ctx);

    /** 经典链形态：串联下一节点（由 ReviewRuleChain 自动装配） */
    ReviewRule setNext(ReviewRule next);

}