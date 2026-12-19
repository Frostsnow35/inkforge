package com.inkforge.manuscript.state;

/**
 * 状态流转触发来源（t_status_log.trigger_type，A-6/A-7）。
 */
public enum TransitionTrigger {
    /** 用户操作（提交审稿、终审确认、手动标记复盘等） */
    USER,
    /** Agent 动作（审稿结论、Agent 改稿等） */
    AGENT,
    /** 流水线编排（M4） */
    PIPELINE,
    /** 系统内部（定时任务等） */
    SYSTEM
}