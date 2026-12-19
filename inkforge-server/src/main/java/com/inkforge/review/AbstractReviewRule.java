package com.inkforge.review;

/**
 * 审稿规则基类（任务 M1-10）：持有链式 next 引用（经典责任链形态），
 * 子类只需实现 ruleId/order/evaluate。
 */
public abstract class AbstractReviewRule implements ReviewRule {

    private ReviewRule next;

    @Override
    public ReviewRule setNext(ReviewRule next) {
        this.next = next;
        return next;
    }

    /** 下一节点（ReviewRuleChain 全量遍历时使用） */
    protected ReviewRule next() {
        return next;
    }
}