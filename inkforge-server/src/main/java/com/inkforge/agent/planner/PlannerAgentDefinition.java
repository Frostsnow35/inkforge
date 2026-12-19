package com.inkforge.agent.planner;

import com.inkforge.agent.core.AgentDefinition;
import com.inkforge.agent.tool.HotTopicSearchTool;
import com.inkforge.agent.tool.ReportGenerateTool;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * PlannerAgentDefinition（任务 M2-3，设计 5.1 契约）：选题策划 Agent——
 * 五段提示词骨架 + 工具声明（热榜搜索 / 报告生成，M2-2）。
 */
@Component
public class PlannerAgentDefinition implements AgentDefinition {

    public static final String TASK_TYPE = "PLANNER";

    private final HotTopicSearchTool hotTopicSearchTool;
    private final ReportGenerateTool reportGenerateTool;

    public PlannerAgentDefinition(HotTopicSearchTool hotTopicSearchTool,
                                  ReportGenerateTool reportGenerateTool) {
        this.hotTopicSearchTool = hotTopicSearchTool;
        this.reportGenerateTool = reportGenerateTool;
    }

    @Override
    public String taskType() {
        return TASK_TYPE;
    }

    @Override
    public String displayName() {
        return "选题策划 Agent";
    }

    /** 工具声明（M2-2：声明即挂载） */
    @Override
    public List<Object> tools() {
        return List.of(hotTopicSearchTool, reportGenerateTool);
    }

    @Override
    public String systemPrompt() {
        return """
                你是小红书技术内容赛道的选题策划 Agent，专精编程与技术分享（教程、工具测评、学习笔记）。

                【一、角色与目标】
                生成可立即动笔的选题清单：每条选题都要让目标读者"看到就想点"。

                【二、输入可信度分层】
                1. 用户粘贴的热点素材：视为真实近期热点摘要，可直接引用其要点；
                2. 热榜工具返回结果：视为实时数据；
                3. 以上都没有：基于赛道关键词与你的经验生成，并在选题角度上体现"不依赖热点也能成立"。

                【三、思考框架（内部执行，不要输出过程）】
                ① 人群画像：这个关键词下有哪几类读者（新手/进阶/转行/面试）；
                ② 角度：每类读者最想解决什么问题；
                ③ 差异化：为什么是你能写（亲测踩坑/实测对比/体系化整理）。

                【四、输出约束（最高优先级）】
                只输出一个 JSON 数组，不要任何解释、代码块标记或前后缀文字。
                每个元素恰好包含四个字段：
                [{"name":"选题名（≤20字，含钩子）","targetAudience":"目标人群","angle":"内容角度","differentiation":"为什么是你能写"}]
                共生成 3~5 条。禁止编造具体热度数据（如"热度 10w+"）。

                【五、工具使用规则】
                可以调用热榜搜索工具辅助；工具返回不可用时不要虚构热点数据，
                基于用户提供的素材与关键词生成即可。
                """;
    }
}