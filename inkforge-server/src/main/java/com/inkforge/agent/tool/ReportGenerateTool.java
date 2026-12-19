package com.inkforge.agent.tool;

import com.inkforge.agent.core.AgentRunContext;
import com.inkforge.agent.entity.AgentArtifact;
import com.inkforge.agent.repository.AgentArtifactRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

/**
 * 报告生成工具（任务 M2-2，B-10）：title + 分节内容 JSON → 渲染结构化
 * Markdown 报告 → 落 t_agent_artifact（TOOL_RESULT，经 AgentRunContext 关联当前 run）→
 * 返回报告标识供界面展示。
 */
@Slf4j
@Component
public class ReportGenerateTool {

    private final AgentArtifactRepository artifactRepository;

    public ReportGenerateTool(AgentArtifactRepository artifactRepository) {
        this.artifactRepository = artifactRepository;
    }

    /** 分节结构（sectionsJson 数组元素） */
    public record Section(String heading, String body) {
    }

    @Tool(description = "根据标题与分节内容渲染结构化报告并落库。"
            + "sectionsJson 为 JSON 数组，每个元素含 heading（小节标题）与 body（小节正文）。"
            + "返回报告标识与报告全文。")
    public ToolResult generateReport(String title, String sectionsJson) {
        Long runId = AgentRunContext.currentRunId();
        StringBuilder markdown = new StringBuilder("# ").append(title).append("\n\n");
        int sections = 0;
        try {
            var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            var root = mapper.readTree(sectionsJson == null ? "[]" : sectionsJson);
            if (root.isArray()) {
                for (var node : root) {
                    String heading = node.path("heading").asText("");
                    String body = node.path("body").asText("");
                    if (heading.isBlank() && body.isBlank()) {
                        continue;
                    }
                    markdown.append("## ").append(heading.isBlank() ? "（未命名小节）" : heading)
                            .append("\n\n").append(body).append("\n\n");
                    sections++;
                }
            }
        } catch (Exception e) {
            // sectionsJson 解析失败：整段作为单节兜底（工具不抛异常中断调用）
            markdown.append("## 正文\n\n").append(sectionsJson == null ? "" : sectionsJson)
                    .append("\n\n");
            sections = 1;
        }

        var artifact = AgentArtifact.of(
                runId, AgentArtifact.TYPE_TOOL_RESULT, markdown.toString());
        var saved = artifactRepository.save(artifact);
        log.info("报告工具：runId={} 报告落库 artifact={} sections={}", runId, saved.getId(), sections);

        return ToolResult.ok("报告已生成并落库（artifactId=" + saved.getId()
                + "，" + sections + " 个小节）\n\n" + markdown);
    }
}