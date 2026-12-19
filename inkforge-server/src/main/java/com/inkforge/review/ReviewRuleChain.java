package com.inkforge.review;

import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 审稿责任链（任务 M1-10；责任链变体学习点）：
 * Spring 收集全部 {@link ReviewRule} Bean，按 order 升序 setNext 串链；
 * 执行为**不短路变体**：从链头逐节点全量执行（isActive 条件跳过 INACTIVE），
 * 结论聚合进 ReviewContext（开闭原则：新增规则 = 新增 Bean，链代码零改动）。
 */
@Component
public class ReviewRuleChain {

    private final AbstractReviewRule head;
    private final List<AbstractReviewRule> orderedRules;

    public ReviewRuleChain(List<ReviewRule> ruleBeans) {
        this.orderedRules = ruleBeans.stream()
                .sorted(Comparator.comparingInt(ReviewRule::order))
                .map(rule -> (AbstractReviewRule) rule)
                .toList();
        // 经典链形态：按 order 串 next
        for (int i = 0; i < orderedRules.size() - 1; i++) {
            orderedRules.get(i).setNext(orderedRules.get(i + 1));
        }
        this.head = orderedRules.isEmpty() ? null : orderedRules.get(0);
    }

    /**
     * 执行完整审稿链（不短路）：从链头开始逐节点评估，返回累积后的上下文。
     */
    public ReviewContext execute(ReviewContext ctx) {
        AbstractReviewRule current = head;
        while (current != null) {
            if (current.isActive(ctx)) {
                current.evaluate(ctx);
            } else {
                ctx.addResult(current.ruleId(), ReviewContext.RuleResult.INACTIVE,
                        "规则未激活", "-", "-");
            }
            current = (AbstractReviewRule) current.next();
        }
        return ctx;
    }

    /** 已装配的规则清单（按执行顺序，报告/调试用） */
    public List<String> chainSummary() {
        return orderedRules.stream().map(r -> r.order() + ":" + r.ruleId()).toList();
    }
}