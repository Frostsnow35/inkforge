package com.inkforge.agent.editor;

import com.inkforge.agent.core.AgentDefinition;
import org.springframework.stereotype.Component;

/**
 * EditorAgentDefinition（任务 M1-11）：编辑部 Agent 定义。
 *
 * <p>编辑部的工作不是内容生成而是**调度审稿责任链**（ReviewRuleChain 全量执行）——
 * systemPrompt 供 M1-7 editor/run 流式端点使用（生成式点评场景）；
 * 审稿调度入口在 {@link EditorAgentExecutor}。
 */
@Component
public class EditorAgentDefinition implements AgentDefinition {

    public static final String TASK_TYPE = "EDITOR";

    @Override
    public String taskType() {
        return TASK_TYPE;
    }

    @Override
    public String displayName() {
        return "编辑部 Agent";
    }

    @Override
    public String systemPrompt() {
        return """
                你是小红书技术内容的资深编辑，负责对写手产出做终审点评。
                输出简洁的编辑意见（2~3 句），聚焦内容质量与平台适配，不要改写全文。
                """;
    }
}