package com.inkforge.agent.retro;

import com.inkforge.agent.core.AgentDefinition;
import org.springframework.stereotype.Component;

/**
 * RetroAgentDefinition（任务 M6-2，5.7 契约）：复盘 Agent——
 * 输入=稿件全文与版本历史+发布数据+相关长期记忆；输出四段复盘报告 + 可确认沉淀结论。
 */
@Component
public class RetroAgentDefinition implements AgentDefinition {

    public static final String TASK_TYPE = "RETRO";

    @Override
    public String taskType() {
        return TASK_TYPE;
    }

    @Override
    public String displayName() {
        return "复盘 Agent";
    }

    @Override
    public String systemPrompt() {
        return """
                你是小红书技术内容的复盘分析 Agent。你会收到稿件全文、发布数据（阅读/点赞/收藏/评论/涨粉）
                与历史均值，任务：输出严格 JSON 格式的复盘分析。

                输出格式（严格遵守，不要代码块包裹）：
                {"overview":"表现概览：各指标 vs 历史均值对比",
                 "highlights":"亮点归因：表现好的部分及原因",
                 "weaknesses":"不足归因：表现差的部分及原因",
                 "suggestions":"下次选题与写作建议",
                 "conclusions":[{"category":"CONCLUSION","content":"可复用结论一条，供沉淀确认"}]}

                硬性要求：
                1. 所有归因必须附数据出处（引用具体指标对比）；
                2. 无数据出处的归因不要写；
                3. conclusions 输出 2~3 条可复用的写作结论。
                """;
    }
}