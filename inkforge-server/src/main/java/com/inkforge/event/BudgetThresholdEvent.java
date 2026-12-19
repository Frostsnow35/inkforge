package com.inkforge.event;

import java.util.Map;

/**
 * 预算阈值事件（任务 M4-8，H-3/拍板#7）：达 80%/100% 阈值发布 →
 * UiEventBridge → 前端 BudgetBanner（黄色/红色横幅）。
 */
public class BudgetThresholdEvent extends InkForgeEvent {

    public static final String TYPE = "BUDGET";

    public BudgetThresholdEvent(Object source, double percent, String level,
                                double totalCost, double monthlyLimit) {
        super(source, TYPE, Map.of(
                "percent", Math.round(percent * 10) / 10.0,
                "level", level,
                "totalCost", totalCost,
                "monthlyLimit", monthlyLimit));
    }
}