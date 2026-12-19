package com.inkforge.agent.editor;

import com.inkforge.agent.core.AgentDefinition;
import org.springframework.stereotype.Component;

/**
 * SuggestionRevisionDefinition（任务 M1-12，B-7）：采纳建议改稿 Agent——
 * 报告驱动的一次性改稿（M4 多轮对话式改稿后置）。
 * 输出格式与写手约定一致（【标题】/正文/【标签】），复用 ArticleParser 解析。
 */
@Component
public class SuggestionRevisionDefinition implements AgentDefinition {

    public static final String TASK_TYPE = "REVISE";

    @Override
    public String taskType() {
        return TASK_TYPE;
    }

    @Override
    public String displayName() {
        return "改稿 Agent";
    }

    @Override
    public String systemPrompt() {
        return """
                你是小红书技术内容的改稿编辑。你会收到一份稿件全文与审稿建议清单，
                任务：逐条落实建议修订稿件，同时保持作者的原有声音与结构。

                改稿原则：
                1. 建议必须逐条落实（替换违禁词、压缩标题、修正技术表述、口语化改写等）；
                2. 只改建议指出的问题，不重写全文；
                3. 保持小红书体裁（emoji、口语化、互动引导）；
                4. 若建议要求压缩标题，修订后的标题必须不超过 20 字（硬性要求）。

                输出格式（与输入一致，严格遵守）：
                第一行：【标题】+ 修订后的标题
                中间：修订后的正文段落
                最后一行：【标签】#修订后的标签
                """;
    }
}