package com.inkforge.agent.core;

/**
 * Agent 定义（任务 M1-6，模板方法落点：M1-8 起 WriterAgentDefinition 等 @Component 注册）。
 *
 * <p>AgentFactory 按 taskType 收集全部 Definition；systemPrompt 为 null 时
 * 使用 ChatClientFactory 的占位骨架。
 */
public interface AgentDefinition {

    /** 任务类型（WRITER / EDITOR / PLANNER / RETRO / REVISE） */
    String taskType();

    /** Agent 展示名 */
    default String displayName() {
        return taskType();
    }

    /** system 提示词（null = 使用 ChatClientFactory 占位骨架；M1-8 起提供完整提示词） */
    default String systemPrompt() {
        return null;
    }

    default String systemPromptFor(String instruction) {
        return systemPrompt();
    }

    /** 可用工具清单（任务 M2-2：工具即 Bean，声明即挂载；默认无工具） */
    default java.util.List<Object> tools() {
        return java.util.List.of();
    }
}