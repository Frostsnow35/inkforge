package com.inkforge.manuscript.state;

import lombok.Getter;

/**
 * 稿件状态枚举（A-6，与 t_manuscript.status 对应）。
 * 合法流转见 {@link ManuscriptStateMachine}。
 */
@Getter
public enum ManuscriptStatus {

    DRAFT("草稿"),
    AI_REVIEWING("AI 审稿中"),
    TO_REVISE("待修改"),
    FINAL_REVIEW("人工终审"),
    PUBLISHED("已发布"),
    RETROED("已复盘");

    private final String label;

    ManuscriptStatus(String label) {
        this.label = label;
    }
}